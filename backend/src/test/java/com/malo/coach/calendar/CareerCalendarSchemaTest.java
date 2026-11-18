package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.springframework.transaction.annotation.Propagation;

import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = "coach.catalog.import.enabled=false")
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class CareerCalendarSchemaTest {

    private static final LocalDate SEASON_START = LocalDate.of(2026, 8, 15);

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    @Autowired
    private ClubRepository clubs;

    @Autowired
    private CareerSeasonService seasonService;

    @Test
    void storesAndReadsTheFullPilotLeagueSchedule() {
        long seasonId = createSeason("coach");
        long competitionId = createCompetition(seasonId);

        List<Long> teams = IntStream.range(0, 8)
                .mapToObj(index -> createTeam(
                        seasonId,
                        index == 0 ? "Coach FC" : "Adversaire " + index,
                        index == 0))
                .toList();

        var fixtures = new LeagueScheduleGenerator().generate(teams);

        for (var fixture : fixtures) {
            insertFixture(
                    seasonId,
                    competitionId,
                    fixture.round(),
                    SEASON_START.plusWeeks(fixture.round() - 1L),
                    fixture.homeTeamId(),
                    fixture.awayTeamId());
        }

        long fixtureCount = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM career_fixtures
                WHERE competition_id = ?
                """, Long.class, competitionId);

        assertEquals(56L, fixtureCount);

        long playerTeamId = teams.getFirst();

        var nextMatch = jdbc.queryForObject("""
                SELECT round_no, scheduled_on
                FROM career_fixtures
                WHERE season_id = ?
                  AND (home_team_id = ? OR away_team_id = ?)
                ORDER BY scheduled_on, id
                LIMIT 1
                """, (row, index) -> new NextMatch(
                row.getInt("round_no"),
                row.getObject("scheduled_on", LocalDate.class)),
                seasonId, playerTeamId, playerTeamId);

        assertEquals(new NextMatch(1, SEASON_START), nextMatch);
    }

    @Test
    void rejectsAnOpponentFromAnotherCareerSeason() {
        long seasonId = createSeason("first");
        long otherSeasonId = createSeason("second");

        long competitionId = createCompetition(seasonId);
        long homeTeamId = createTeam(seasonId, "Club du joueur", true);
        long foreignTeamId = createTeam(otherSeasonId, "Équipe d'une autre saison", true);

        assertThrows(DataIntegrityViolationException.class,
                () -> insertFixture(seasonId, competitionId, 1, SEASON_START, homeTeamId, foreignTeamId));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void initializesThePilotSeasonOnlyOnceForAnExistingClub() {
        String email = "pilot-season@test.fr";

        User owner = users.saveAndFlush(
                new User("pilot-season", email, "hashedPassword"));

        Club club = clubs.saveAndFlush(
                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

        var first = seasonService.initializePilotSeason(email);
        var second = seasonService.initializePilotSeason(email);

        assertTrue(first.created());
        assertFalse(second.created());
        assertEquals(first.seasonId(), second.seasonId());

        long seasonCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM career_seasons WHERE club_id = ?
                """, Long.class, club.getId());

        long teamCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM career_teams WHERE season_id = ?
                """, Long.class, first.seasonId());

        long competitionCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM career_competitions WHERE season_id = ?
                """, Long.class, first.seasonId());

        long fixtureCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM career_fixtures WHERE season_id = ?
                """, Long.class, first.seasonId());

        String playerTeamName = jdbc.queryForObject("""
                SELECT name
                FROM career_teams
                WHERE season_id = ? AND player_controlled
                """, String.class, first.seasonId());

        assertEquals(1L, seasonCount);
        assertEquals(8L, teamCount);
        assertEquals(1L, competitionCount);
        assertEquals(56L, fixtureCount);
        assertEquals("Malo FC", playerTeamName);
    }

    @Test
    @WithMockUser(username = "calendar-api@test.fr")
    void initializesTheSeasonAndReturnsTheFirstMatch() throws Exception {
        User owner = users.saveAndFlush(
                new User("calendar-api", "calendar-api@test.fr", "hashedPassword"));

        clubs.saveAndFlush(
                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

        String endpoint = "/api/clubs/me/calendar";

        mockMvc.perform(get(endpoint + "/next-match"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post(endpoint + "/season").with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seasonId").isNumber())
                .andExpect(jsonPath("$.created").value(true));

        mockMvc.perform(post(endpoint + "/season").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(false));

        mockMvc.perform(get(endpoint + "/next-match"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchId").isNumber())
                .andExpect(jsonPath("$.competitionCode").value("PILOT_LEAGUE"))
                .andExpect(jsonPath("$.round").value(1))
                .andExpect(jsonPath("$.scheduledOn").value("2026-08-15"))
                .andExpect(jsonPath("$.homeTeam").value("Malo FC"))
                .andExpect(jsonPath("$.awayTeam").value("Union Nord"))
                .andExpect(jsonPath("$.playerAtHome").value(true));
    }

    @Test
    void rejectsUnauthenticatedCalendarRequests() throws Exception {
        String endpoint = "/api/clubs/me/calendar";

        mockMvc.perform(get(endpoint + "/next-match"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(endpoint + "/season").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "calendar-month@test.fr")
    void returnsOnlyThePlayersMatchesForTheRequestedMonth() throws Exception {
        User owner = users.saveAndFlush(
                new User("calendar-month", "calendar-month@test.fr", "hashedPassword"));

        clubs.saveAndFlush(
                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

        String endpoint = "/api/clubs/me/calendar";

        mockMvc.perform(get(endpoint + "/matches").param("month", "2026-08"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post(endpoint + "/season").with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(get(endpoint + "/matches").param("month", "2026-08"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].scheduledOn").value("2026-08-15"))
                .andExpect(jsonPath("$[0].homeTeam").value("Malo FC"))
                .andExpect(jsonPath("$[0].awayTeam").value("Union Nord"))
                .andExpect(jsonPath("$[1].scheduledOn").value("2026-08-22"))
                .andExpect(jsonPath("$[2].scheduledOn").value("2026-08-29"));

        mockMvc.perform(get(endpoint + "/matches").param("month", "2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].scheduledOn").value("2026-09-05"));

        mockMvc.perform(get(endpoint + "/matches").param("month", "2026-13"))
                .andExpect(status().isBadRequest());
    }

    private long createSeason(String key) {
        User owner = users.saveAndFlush(
                new User(key, key + "@test.fr", "hashedPassword"));

        Club club = clubs.saveAndFlush(
                new Club(owner, "Club " + key, "Coach Arena", "Montpellier", "France"));

        return jdbc.queryForObject("""
                INSERT INTO career_seasons (club_id, starts_on)
                VALUES (?, ?)
                RETURNING id
                """, Long.class, club.getId(), SEASON_START);
    }

    private long createCompetition(long seasonId) {
        return jdbc.queryForObject("""
                INSERT INTO career_competitions (season_id, code, name)
                VALUES (?, 'PILOT_LEAGUE', 'Ligue pilote')
                RETURNING id
                """, Long.class, seasonId);
    }

    private long createTeam(long seasonId, String name, boolean playerControlled) {
        return jdbc.queryForObject("""
                INSERT INTO career_teams (season_id, name, player_controlled)
                VALUES (?, ?, ?)
                RETURNING id
                """, Long.class, seasonId, name, playerControlled);
    }

    private void insertFixture(
            long seasonId,
            long competitionId,
            int round,
            LocalDate date,
            long homeTeamId,
            long awayTeamId) {
        jdbc.update("""
                INSERT INTO career_fixtures
                    (season_id, competition_id, round_no, scheduled_on, home_team_id, away_team_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """, seasonId, competitionId, round, date, homeTeamId, awayTeamId);
    }

    private record NextMatch(int round, LocalDate date) {
    }
}