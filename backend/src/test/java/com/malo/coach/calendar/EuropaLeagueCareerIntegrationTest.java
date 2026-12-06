package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.ClubService;
import com.malo.coach.club.CreateClubRequest;
import com.malo.coach.club.EuropeanChoice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"coach.europa-league.enabled=true", "coach.champions-league.enabled=true",
        "coach.catalog.import.enabled=false", "coach.catalog.organizations-import.enabled=false"})
@Testcontainers
@AutoConfigureMockMvc
@Transactional
class EuropaLeagueCareerIntegrationTest {
    private static final String EMAIL = "c3-career@example.test";
    private static final String EUROPA = ChampionsLeagueCalendarRepository.EUROPA;
    private static final String API = "/api/clubs/me/calendar";

    @Container static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private ClubService clubs;
    @Autowired private CareerSeasonService seasons;
    @Autowired private CareerMatchSimulationService simulation;
    @Autowired private LiveMatchSessionService live;
    @Autowired private ClubHistoryService history;
    @Autowired private MockMvc mvc;

    @BeforeEach
    void catalog() {
        var historical = InitialEuropeanRankings.load();
        var divisions = Map.of("France", new InitialEuropeanRankings.Key("api-football", "61"),
                "England", new InitialEuropeanRankings.Key("wikidata", "Q9448"),
                "Germany", new InitialEuropeanRankings.Key("wikidata", "Q82595"),
                "Spain", new InitialEuropeanRankings.Key("wikidata", "Q324867"),
                "Italy", new InitialEuropeanRankings.Key("api-football", "135"));
        divisions.forEach((country, league) -> {
            long leagueId = jdbc.queryForObject("""
                    INSERT INTO leagues (name, country, division_level, source, source_league_id)
                    VALUES (?, ?, 1, ?, ?) RETURNING id
                    """, Long.class, country, country, league.source(), league.id());
            for (var club : historical.get(league).subList(0, 10)) {
                long clubId = jdbc.queryForObject("""
                        INSERT INTO real_clubs (name, league_id, source, source_club_id)
                        VALUES (?, ?, ?, ?) RETURNING id
                        """, Long.class, country + " " + club.id(), leagueId, club.source(), club.id());
                for (String position : List.of("G", "DG", "DC", "DC", "DD", "MDC", "MC", "MOC", "AG", "AD", "BU")) {
                    jdbc.update("""
                            INSERT INTO players (name, position, overall_rating, real_club_id)
                            VALUES (?, ?, 75, ?)
                            """, country + " " + position, position, clubId);
                }
            }
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void playsAnEntireEditionWithLiveAndQuickMatchesAndRetainsTheChampion(boolean forceElimination) throws Exception {
        long season = initialize(EMAIL, EuropeanChoice.EUROPA_LEAGUE);
        assertTrue(seasons.findChampionsLeague(EMAIL, season).isEmpty());
        var initial = seasons.findEuropaLeague(EMAIL, season).orElseThrow();
        assertEquals(16, initial.plan().participants().size());
        assertEquals(4, initial.plan().participants().stream()
                .filter(p -> p.leagueId() == initial.extraLeagueId()).count());
        assertEquals(7, initial.plan().matchdays().size());
        assertEquals(8, initial.knockout().ties().size());
        assertEquals(16, initial.results().size());
        assertTrue(initial.nextMatch().isPresent());
        assertTrue(initial.plan().matchdays().stream().allMatch(day -> day.date().getDayOfWeek() == DayOfWeek.THURSDAY));
        mvc.perform(get(API + "/features").with(user(EMAIL))).andExpect(status().isOk())
                .andExpect(jsonPath("$.europaLeagueEnabled").value(true));
        mvc.perform(get(API + "/europa-league").param("seasonId", Long.toString(season)).with(user(EMAIL)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.extraLeagueId").isNumber())
                .andExpect(jsonPath("$.knockout.ties.length()").value(8));

        LocalDate previous = LocalDate.MIN;
        int playedEuropa = 0;
        for (int guard = 0; guard < 40; guard++) {
            var next = seasons.findNextMatch(EMAIL);
            if (next.isEmpty()) break;
            var match = next.orElseThrow();
            assertTrue(match.scheduledOn().isAfter(previous));
            previous = match.scheduledOn();
            if (EUROPA.equals(match.competitionCode()) && playedEuropa++ == 0) {
                var kickoff = live.start(EMAIL, match.matchId());
                assertTrue(live.advance(EMAIL, match.matchId(), kickoff.endMinute()).finished());
                var result = live.finish(EMAIL, match.matchId());
                assertEquals(result, live.finish(EMAIL, match.matchId()));
                if (forceElimination) {
                    // Déficit de l'aller imposé dans la base de test pour exercer la fin de saison sans joueur en C3.
                    jdbc.update("UPDATE career_fixtures SET home_goals = ?, away_goals = ? WHERE id = ?",
                            match.playerAtHome() ? 0 : 100, match.playerAtHome() ? 100 : 0, match.matchId());
                }
            } else {
                var result = simulation.playMatch(EMAIL, match.matchId());
                assertEquals(result, simulation.playMatch(EMAIL, match.matchId()));
            }
        }
        assertTrue(playedEuropa >= 2);
        if (forceElimination) assertEquals(2, playedEuropa);
        assertTrue(seasons.findNextMatch(EMAIL).isEmpty());
        assertTrue(seasons.findPilotSeason(EMAIL).orElseThrow().completed());
        var completed = seasons.findEuropaLeague(EMAIL, season).orElseThrow();
        assertEquals(initial.extraLeagueId(), completed.extraLeagueId());
        assertEquals(initial.plan().matchdays(), completed.plan().matchdays());
        assertEquals(initial.plan().fixtures(), completed.plan().fixtures().subList(0, 16));
        assertEquals(29, completed.results().size());
        assertTrue(completed.results().stream().allMatch(ChampionsLeagueCalendarRepository.PlayedFixture::played));
        var finalTie = completed.knockout().ties().getLast();
        assertTrue(finalTie.matches().getFirst().neutralVenue());
        var champion = completed.knockout().champion().orElseThrow();
        assertEquals(finalTie.winner().orElseThrow(), champion);
        long clubId = jdbc.queryForObject("SELECT club_id FROM career_seasons WHERE id = ?", Long.class, season);
        assertEquals(playedEuropa, jdbc.queryForObject("""
                SELECT count(*) FROM club_supporter_events e
                JOIN career_fixtures f ON f.id = e.fixture_id WHERE f.competition_id = ?
                """, Integer.class, completed.plan().competitionId()));
        assertEquals(champion.playerControlled() ? 1 : 0, history.findTrophyCounts(clubId).europaLeague());
        assertEquals(completed, seasons.findEuropaLeague(EMAIL, season).orElseThrow());
        int position = seasons.findPilotLeagueStandings(EMAIL).stream().filter(CareerLeagueStanding::playerControlled)
                .findFirst().orElseThrow().position();
        long following = seasons.startNextSeason(EMAIL).seasonId();
        assertEquals(position >= 5 && position <= 7, seasons.findEuropaLeague(EMAIL, following).orElseThrow()
                .teams().stream().anyMatch(ChampionsLeaguePhaseService.Team::playerControlled));
        assertEquals(completed, seasons.findEuropaLeague(EMAIL, season).orElseThrow());
    }

    @Test
    void reservesDisjointParticipantsAndKeepsThePlayersChoice() {
        for (var choice : List.of(EuropeanChoice.CHAMPIONS_LEAGUE, EuropeanChoice.NONE)) {
            String email = choice.name().toLowerCase(java.util.Locale.ROOT) + "@example.test";
            long season = initialize(email, choice);
            var europa = seasons.findEuropaLeague(email, season).orElseThrow();
            assertTrue(europa.teams().stream().noneMatch(ChampionsLeaguePhaseService.Team::playerControlled));
            var champions = seasons.findChampionsLeague(email, season);
            assertEquals(choice == EuropeanChoice.CHAMPIONS_LEAGUE, champions.isPresent());
            champions.ifPresent(c1 -> {
                assertTrue(c1.teams().stream().noneMatch(europa.teams()::contains));
                assertTrue(c1.plan().matchdays().stream().noneMatch(a ->
                        europa.plan().matchdays().stream().anyMatch(b -> a.date().equals(b.date()))));
            });
        }
    }

    private long initialize(String email, EuropeanChoice choice) {
        users.saveAndFlush(new User(email.substring(0, email.indexOf('@')), email, "hash"));
        clubs.createClub(email, new CreateClubRequest("Club C3", "Stade", "Ville", "France", null, "lion",
                "classique", "#112233", "#334455", "#556677", choice));
        return seasons.initializePilotSeason(email).seasonId();
    }
}
