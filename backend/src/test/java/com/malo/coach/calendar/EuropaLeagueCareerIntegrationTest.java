package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.ClubService;
import com.malo.coach.club.CreateClubRequest;
import com.malo.coach.club.EuropeanChoice;
import jakarta.persistence.EntityManager;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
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
    @Autowired private CareerForeignLeagueSimulator foreign;
    @Autowired private CareerForeignLeagueRepository foreignRepository;
    @Autowired private ChampionsLeagueCalendarRepository european;
    @Autowired private CareerCalendarRepository calendar;
    @Autowired private CareerSeasonReportRepository seasonReports;
    @Autowired private InternationalBallonOrRepository international;
    @Autowired private EntityManager entityManager;
    @MockitoSpyBean private MatchScoreSimulator simulator;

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
                            VALUES (?, ?, ?, ?)
                            """, country + " " + position, position, country.equals("France") ? 65 : 75, clubId);
                }
            }
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void playsAnEntireEditionWithLiveAndQuickMatchesAndRetainsTheChampion(boolean forceElimination) throws Exception {
        long season = initialize(EMAIL, EuropeanChoice.EUROPA_LEAGUE);
        long clubId = jdbc.queryForObject("SELECT club_id FROM career_seasons WHERE id = ?", Long.class, season);
        if (!forceElimination) {
            guaranteeForeignFinalists(clubId);
        }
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
                    jdbc.update("UPDATE career_match_coverage SET complete = FALSE WHERE fixture_id = ?", match.matchId());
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
        assertEquals(playedEuropa, jdbc.queryForObject("""
                SELECT count(*) FROM club_supporter_events e
                JOIN career_fixtures f ON f.id = e.fixture_id WHERE f.competition_id = ?
                """, Integer.class, completed.plan().competitionId()));
        assertEquals(champion.playerControlled() ? 1 : 0, history.findTrophyCounts(clubId).europaLeague());
        assertEquals(completed, seasons.findEuropaLeague(EMAIL, season).orElseThrow());
        int position = seasons.findPilotLeagueStandings(EMAIL).stream().filter(CareerLeagueStanding::playerControlled)
                .findFirst().orElseThrow().position();
        var historical = european.findRankings(season);
        assertTrue(foreignRepository.findDivisions(clubId, season).isEmpty());
        var foreignDivisions = foreign.foreignDivisions(clubId, season);
        var original = Map.<Long, List<CareerForeignLeagueRepository.StoredResult>>of();
        if (forceElimination) {
            for (long division : foreignDivisions) {
                foreign.simulate(clubId, season, division, 17);
            }
            original = foreignDivisions.stream().collect(java.util.stream.Collectors.toMap(division -> division,
                    division -> foreignRepository.findResults(clubId, season, division)));
        }
        long start = System.nanoTime();
        long following = seasons.startNextSeason(EMAIL).seasonId();
        double transitionMillis = (System.nanoTime() - start) / 1e6;
        if (forceElimination) {
            assertEquals(0L, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM career_player_awards WHERE season_id = ? AND distinction = 'ballon-or'
                    """, Long.class, season));
        }
        System.out.printf("PERF-02C transition avec C1/C3, 40 clubs étrangers, reprise=%s: %.1f ms%n",
                forceElimination, (System.nanoTime() - start) / 1_000_000.0);
        assertEquals(position >= 5 && position <= 7, seasons.findEuropaLeague(EMAIL, following).orElseThrow()
                .teams().stream().anyMatch(ChampionsLeaguePhaseService.Team::playerControlled));
        assertEquals(completed, seasons.findEuropaLeague(EMAIL, season).orElseThrow());
        var champions = seasons.findChampionsLeague(EMAIL, following).orElseThrow();
        var europa = seasons.findEuropaLeague(EMAIL, following).orElseThrow();
        assertEquals(24, champions.plan().participants().size());
        assertEquals(16, europa.plan().participants().size());
        var championsTeams = champions.plan().participants().stream()
                .map(ChampionsLeagueCalendarRepository.Participant::teamId).collect(java.util.stream.Collectors.toSet());
        assertTrue(europa.plan().participants().stream().noneMatch(team -> championsTeams.contains(team.teamId())));
        var official = european.findRankings(following);
        var divisions = foreignRepository.findDivisions(clubId, season);
        assertEquals(4, divisions.size());
        assertTrue(foreignRepository.findDivisions(clubId, following).isEmpty());
        assertEquals(historical, european.findRankings(season));
        for (long division : divisions) {
            var ranked = foreign.findStandings(clubId, season, division).stream()
                    .map(ForeignLeagueTable.Standing::clubId).toList();
            assertEquals(ranked, official.get(division));
            assertEquals(Set.copyOf(ranked.subList(0, 5)), participantIds(champions.plan(), division));
            int quota = division == europa.extraLeagueId() ? 4 : 3;
            assertEquals(Set.copyOf(ranked.subList(5, 5 + quota)), participantIds(europa.plan(), division));
            assertEquals(90, foreignRepository.findResults(clubId, season, division).size());
            assertEquals(1980, foreignRepository.findPerformances(clubId, season, division).size());
            if (forceElimination) {
                assertEquals(original.get(division), foreignRepository.findResults(clubId, season, division));
            }
        }
        if (!forceElimination) {
            long award = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM career_player_awards WHERE season_id = ? AND distinction = 'ballon-or'
                    """, Long.class, season);
            assertEquals(1, award);
            var winners = divisions.stream().collect(java.util.stream.Collectors.toMap(division -> division,
                    division -> official.get(division).getFirst()));
            long leagueWinner = calendar.findPilotLeagueStandings(season).getFirst().teamId();
            long cupWinner = seasonReports.findCupWinner(season).orElseThrow().teamId();
            long read = System.nanoTime();
            var entries = international.candidates(clubId, season, leagueWinner, cupWinner, winners).orElseThrow();
            long sort = System.nanoTime();
            var ranking = InternationalBallonOr.rank(entries);
            System.out.printf("PERF-05C fixtures=%d rows=%d candidates=%d transitionMs=%.1f readMs=%.1f rankMs=%.1f%n",
                    jdbc.queryForObject("SELECT COUNT(*) FROM career_fixtures WHERE season_id = ?", Long.class, season),
                    jdbc.queryForObject("""
                            SELECT COUNT(*) FROM career_match_performances p
                            JOIN career_fixtures f ON f.id = p.fixture_id WHERE f.season_id = ?
                    """, Long.class, season), entries.size(), transitionMillis,
                    (sort - read) / 1e6, (System.nanoTime() - sort) / 1e6);
            ranking.stream().limit(5).forEach(entry -> System.out.println("PERF-05C " + entry));
            assertTrue(entries.stream().anyMatch(entry -> entry.appearances() > 18));
            assertEuropaBonus(entries, champion.teamId(), completed.plan().competitionId());
            assertFinalShootout(season, clubId, completed.plan().competitionId(), leagueWinner, cupWinner, winners);
        }
    }

    private void guaranteeForeignFinalists(long clubId) {
        // The user and the French opponents share the weaker squad strength.
        // There are foreign teams in both halves of the draw. Only the user's first leg uses the live engine.
        jdbc.update("DELETE FROM club_players WHERE club_id = ?", clubId);
        jdbc.update("""
                INSERT INTO club_players (club_id, player_id)
                SELECT ?, p.id FROM players p
                WHERE p.real_club_id = (
                    SELECT MIN(c.id) FROM real_clubs c JOIN leagues l ON l.id = c.league_id
                    WHERE l.country = 'France'
                )
                """, clubId);
        entityManager.clear();
        doAnswer(call -> {
            double home = call.getArgument(0);
            double away = call.getArgument(1);
            return home >= away ? new MatchScoreSimulator.Score(1, 0) : new MatchScoreSimulator.Score(0, 1);
        }).when(simulator).simulate(anyDouble(), anyDouble(), any(RandomGenerator.class), anyBoolean(), anyInt());
    }

    private static void assertEuropaBonus(List<InternationalBallonOr.Entry> candidates, long team, long competition) {
        var players = candidates.stream().filter(entry -> entry.teamId() == team).toList();
        assertFalse(players.isEmpty(), "L'équipe finaliste étrangère doit fournir des candidats éligibles");
        assertTrue(players.stream().anyMatch(entry -> entry.minutes() >= 1800 && entry.appearances() >= 20
                && entry.byCompetition().stream().anyMatch(stats -> stats.competitionId() == competition
                    && stats.appearances() == 7 && stats.minutes() >= 7 * 90)
                && entry.trophies().contains(InternationalBallonOr.Competition.EUROPA)));
    }

    private void assertFinalShootout(long season, long club, long competition, long leagueWinner, long cupWinner,
            Map<Long, Long> winners) {
        long fixture = jdbc.queryForObject("""
                SELECT id FROM career_fixtures WHERE competition_id = ? AND round_no = 13 AND bracket_slot = 1
                """, Long.class, competition);
        long away = jdbc.queryForObject("SELECT away_team_id FROM career_fixtures WHERE id = ?", Long.class, fixture);
        long home = jdbc.queryForObject("SELECT home_team_id FROM career_fixtures WHERE id = ?", Long.class, fixture);
        jdbc.update("""
                UPDATE career_fixtures SET home_goals=1, away_goals=1, home_extra_goals=1, away_extra_goals=1,
                    home_penalties=4, away_penalties=5 WHERE id = ?
                """, fixture);
        jdbc.update("""
                UPDATE career_match_performances p SET minutes=120, goals=CASE WHEN p.player_number = (
                    SELECT MIN(q.player_number) FROM career_match_performances q
                    WHERE q.fixture_id = p.fixture_id AND q.team_id = p.team_id
                ) THEN 1 ELSE 0 END WHERE p.fixture_id = ?
                """, fixture);
        var candidates = international.candidates(club, season, leagueWinner, cupWinner, winners).orElseThrow();
        assertEuropaBonus(candidates, away, competition);
        assertTrue(candidates.stream().anyMatch(entry -> entry.teamId() == home
                && entry.byCompetition().stream().anyMatch(stats -> stats.competitionId() == competition
                    && stats.appearances() == 7)));
        assertFalse(candidates.stream().anyMatch(entry -> entry.teamId() == home
                && entry.trophies().contains(InternationalBallonOr.Competition.EUROPA)));
        jdbc.update("UPDATE career_fixtures SET home_penalties=NULL, away_penalties=NULL WHERE id = ?", fixture);
        assertFalse(european.wonTitle(season, away, EUROPA));
        assertThrows(InternationalBallonOrRepository.InconsistentAwardDataException.class, () -> international.candidates(club, season, leagueWinner, cupWinner, winners));
    }

    private Set<Long> participantIds(ChampionsLeagueCalendarRepository.Plan plan, long division) {
        return plan.participants().stream().filter(team -> team.leagueId() == division)
                .map(ChampionsLeagueCalendarRepository.Participant::realClubId).collect(java.util.stream.Collectors.toSet());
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
