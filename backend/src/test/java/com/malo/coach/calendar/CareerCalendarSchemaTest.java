package com.malo.coach.calendar;

import com.malo.coach.support.IsolatedPostgres;

import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.time.DayOfWeek;
import java.util.SplittableRandom;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.ClubStadiumService;
import com.malo.coach.club.ClubLineupService;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;
import com.malo.coach.club.LineupFormation;
import com.malo.coach.news.ClubNewsRepository;
import com.malo.coach.news.ClubNewsService;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.springframework.transaction.annotation.Propagation;

import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;
import java.util.Set;

import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {"coach.calendar.full-season-adoption=false", "coach.catalog.import.enabled=false", "coach.champions-league.enabled=false",
        "coach.europa-league.enabled=false"})
@AutoConfigureMockMvc
@IsolatedPostgres
@Transactional
class CareerCalendarSchemaTest {

        private static final LocalDate SEASON_START = LocalDate.of(2026, 8, 15);
        private static final String KIT_API = "/api/clubs/me/kits";
        private static final String KIT_PALETTE = """
                {"primaryColor":"#abcdef","secondaryColor":"#123456","detailColor":"#aabbcc"}
                """;

    @Autowired
    private PostgreSQLContainer postgres;

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private JdbcTemplate jdbc;

        @Autowired
        private UserRepository users;

        @Autowired
        private ClubRepository clubs;

        @Autowired
        private ClubStadiumService stadiums;

        @Autowired
        private CareerSeasonService seasonService;

        @Autowired
        private CareerCalendarRepository calendar;

        @Autowired
        private NationalCupRoundService cupRounds;

        @Autowired
        private CareerMatchSimulationService simulationService;

        @Autowired
        private LiveMatchSessionService liveSessions;

        @Autowired
        private PlatformTransactionManager transactions;

        @Autowired
        private PlayerRepository players;

        @Autowired
        private ObjectMapper json;
        @Autowired
        private CareerPlayerMatchStatsRepository playerMatchStats;
        @Autowired
        private ClubLineupService lineups;

        @Autowired
        private ClubHistoryRepository clubHistory;

        @Autowired
        private ClubHistoryService clubHistoryService;

        @Autowired
        private ClubNewsRepository clubNews;

        @Autowired
        private ClubNewsService clubNewsService;

        @Autowired
        private CareerMatchPerformanceRepository matchPerformances;

        @Autowired
        private CareerCompetitionJournal competitionJournal;

        @Autowired
        private CareerAwardRepository careerAwards;

        @Autowired
        private CareerForeignLeagueRepository foreignLeagues;

        @Autowired
        private CareerForeignLeagueSimulator foreignSimulator;

        @Autowired
        private InternationalBallonOrRepository internationalBallonOr;

        @Autowired
        private BallonOrSnapshotRepository podiums;

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void closesARealCareerAtomicallyAndSerializesConcurrentRequests() throws Exception {
                var transaction = new TransactionTemplate(transactions);
                var divisions = transaction.execute(status -> {
                        var ids = List.of(createForeignLeague("France"), createForeignLeague("Angleterre"),
                                        createForeignLeague("Allemagne"), createForeignLeague("Espagne"),
                                        createForeignLeague("Italie"));
                        for (int division = 0; division < ids.size(); division++) {
                                long league = ids.get(division);
                                for (int club = 0; club < (division == 0 || division == 2 ? 18 : 20); club++) {
                                        addSyntheticForeignRoster(league, club);
                                }
                        }
                        return ids;
                });
                String email = "close-foreign-season@test.fr";
                long club = transaction.execute(status -> {
                        var user = users.saveAndFlush(new User("close-foreign-season", email, "hash"));
                        return clubs.saveAndFlush(new Club(user, "Coach", "Stade", "Ville", "France")).getId();
                });
                try {
                        long season = seasonService.initializePilotSeason(email).seasonId();
                        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                                () -> seasonService.startNextSeason(email));
                        assertTrue(foreignLeagues.findDivisions(club, season).isEmpty());

                        transaction.executeWithoutResult(status -> {
                                jdbc.update("UPDATE career_fixtures SET home_goals = 1, away_goals = 0 WHERE season_id = ?", season);
                                long cup = findNationalCupId(season);
                                var teams = jdbc.queryForList("""
                                                SELECT id FROM career_teams WHERE season_id = ? ORDER BY id LIMIT 2
                                                """, Long.class, season);
                                calendar.insertNationalCupFixture(season, cup, 2, 1, SEASON_START.plusMonths(4),
                                                teams.getFirst(), teams.getLast());
                                calendar.insertNationalCupFixture(season, cup, 2, 2, SEASON_START.plusMonths(4),
                                                teams.getLast(), teams.getFirst());
                                calendar.insertNationalCupFixture(season, cup, 3, 1, SEASON_START.plusMonths(5),
                                                teams.getFirst(), teams.getLast());
                                jdbc.update("UPDATE career_fixtures SET home_goals = 1, away_goals = 0 WHERE competition_id = ? AND round_no > 1", cup);
                                jdbc.update("""
                                        INSERT INTO career_match_coverage (fixture_id, source, complete)
                                        SELECT id, 'QUICK', TRUE FROM career_fixtures WHERE season_id = ?
                                        """, season);
                                jdbc.update("""
                                        INSERT INTO career_match_performances
                                            (fixture_id, team_id, player_number, player_name, position, minutes, goals)
                                        SELECT f.id, t.id, player, 'Joueur national ' || player, 'BU', 90,
                                            CASE WHEN player <> 1 THEN 0
                                                 WHEN f.home_team_id = t.id THEN f.home_goals ELSE f.away_goals END
                                        FROM career_fixtures f JOIN career_teams t ON t.id IN (f.home_team_id, f.away_team_id)
                                        CROSS JOIN GENERATE_SERIES(1, 11) player
                                        WHERE f.season_id = ?
                                        """, season);
                        });
                        assertTrue(calendar.isSeasonCompleted(season));

                        jdbc.execute("ALTER TABLE career_competitions ADD CONSTRAINT test_reject_third_foreign "
                                + "CHECK (season_id <> " + season + " OR foreign_league_id <> " + divisions.get(3) + ")");
                        try {
                                assertThrows(DataIntegrityViolationException.class, () -> seasonService.startNextSeason(email));
                        } finally {
                                jdbc.execute("ALTER TABLE career_competitions DROP CONSTRAINT test_reject_third_foreign");
                        }
                        assertTrue(foreignLeagues.findDivisions(club, season).isEmpty());
                        assertEquals(season, calendar.findLatestSeason(club).orElseThrow().id());
                        assertEquals(0, ballonOrCount(season));

                        jdbc.execute("ALTER TABLE career_seasons ADD CONSTRAINT test_reject_next_season "
                                + "CHECK (club_id <> " + club + " OR starts_on < DATE '2027-08-15')");
                        try {
                                assertThrows(DataIntegrityViolationException.class, () -> seasonService.startNextSeason(email));
                        } finally {
                                jdbc.execute("ALTER TABLE career_seasons DROP CONSTRAINT test_reject_next_season");
                        }
                        assertTrue(foreignLeagues.findDivisions(club, season).isEmpty());
                        assertEquals(season, calendar.findLatestSeason(club).orElseThrow().id());
                        assertEquals(0, ballonOrCount(season));

                        String awardKey = "season:" + season + ":ALL:ballon-or:" + SEASON_START;
                        assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM club_news WHERE club_id = ? AND event_key = ?",
                                Long.class, club, awardKey));
                        jdbc.execute("ALTER TABLE career_player_awards ADD CONSTRAINT test_reject_ballon_or "
                                + "CHECK (season_id <> " + season + " OR distinction <> 'ballon-or')");
                        try {
                                assertThrows(DataIntegrityViolationException.class, () -> seasonService.startNextSeason(email));
                        } finally {
                                jdbc.execute("ALTER TABLE career_player_awards DROP CONSTRAINT test_reject_ballon_or");
                        }
                        assertEquals(0, ballonOrCount(season));
                        assertTrue(foreignLeagues.findDivisions(club, season).isEmpty());

                        jdbc.execute("ALTER TABLE club_news ADD CONSTRAINT test_reject_ballon_or_article "
                                + "CHECK (club_id <> " + club + " OR event_key <> '" + awardKey + "')");
                        try {
                                assertThrows(DataIntegrityViolationException.class, () -> seasonService.startNextSeason(email));
                        } finally {
                                jdbc.execute("ALTER TABLE club_news DROP CONSTRAINT test_reject_ballon_or_article");
                        }
                        assertEquals(0, ballonOrCount(season));
                        assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM club_news WHERE club_id = ? AND event_key = ?",
                                Long.class, club, awardKey));
                        assertTrue(foreignLeagues.findDivisions(club, season).isEmpty());

                        String reportPath = "/api/clubs/me/calendar/seasons/" + season + "/report";
                        String preparationPath = reportPath + "/ballon-or";
                        mockMvc.perform(get(reportPath).with(user(email)))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.ballonOr.status").value("NOT_PREPARED"));
                        mockMvc.perform(post(preparationPath).with(user("external@test.fr")).with(csrf()))
                                .andExpect(status().isNotFound());
                        var preparedAward = json.readTree(mockMvc.perform(post(preparationPath).with(user(email)).with(csrf()))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("AVAILABLE"))
                                .andExpect(jsonPath("$.snapshot.formulaVersion").value("A2-G0.627"))
                                .andExpect(jsonPath("$.snapshot.podium.length()").value(3))
                                .andExpect(jsonPath("$.snapshot.podium[2].rank").value(3))
                                .andExpect(jsonPath("$.snapshot.podium[0].byCompetition[0].minutes").isNumber())
                                .andReturn().getResponse().getContentAsString());
                        for (var candidate : preparedAward.get("snapshot").get("podium")) {
                                String team = Long.toString(candidate.get("teamId").asLong());
                                long realClub = candidate.get("card").get("realClubId").asLong();
                                var path = preparedAward.get("clubPaths").get(team).get(0);
                                long division = Long.parseLong(path.get("code").asString().split(":")[1]);
                                int position = foreignSimulator.findStandings(club, season, division).stream()
                                        .filter(row -> row.clubId() == realClub).findFirst().orElseThrow().position();
                                assertEquals(position, path.get("position").asInt());
                                assertEquals(1, preparedAward.get("clubPaths").get(team).size());
                        }
                        mockMvc.perform(get(reportPath).with(user("external@test.fr")))
                                .andExpect(status().isNotFound());
                        String prepared = mockMvc.perform(get(reportPath).with(user(email)))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.ballonOr.status").value("AVAILABLE"))
                                .andExpect(jsonPath("$.clubLeague").exists())
                                .andReturn().getResponse().getContentAsString();
                        assertEquals(prepared, mockMvc.perform(get(reportPath).with(user(email)))
                                .andReturn().getResponse().getContentAsString());
                        assertEquals(preparedAward, json.readTree(prepared).get("ballonOr"));
                        assertEquals(preparedAward.get("snapshot"), json.readTree(jdbc.queryForObject("""
                                SELECT ballon_or_snapshot::text FROM career_player_awards
                                WHERE season_id = ? AND distinction = 'ballon-or'
                                """, String.class, season)));
                        String newsPath = "/api/clubs/me/news";
                        mockMvc.perform(get(newsPath).with(user(email)))
                                .andExpect(jsonPath("$[?(@.ballonOr)].ballonOr").isEmpty());
                        assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM club_news WHERE club_id = ? AND event_key = ?",
                                Long.class, club, awardKey));
                        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                                UPDATE career_player_awards SET ballon_or_snapshot = NULL
                                WHERE season_id = ? AND distinction = 'ballon-or'
                                """, season));

                        var ready = new CyclicBarrier(2);
                        Callable<Long> close = () -> {
                                ready.await(10, TimeUnit.SECONDS);
                                try {
                                        return seasonService.startNextSeason(email).seasonId();
                                } catch (org.springframework.web.server.ResponseStatusException ex) {
                                        assertEquals(409, ex.getStatusCode().value());
                                        return -1L;
                                }
                        };
                        long start = System.nanoTime();
                        long following;
                        try (var executor = Executors.newFixedThreadPool(2)) {
                                var first = executor.submit(close);
                                var second = executor.submit(close);
                                long firstId = first.get(90, TimeUnit.SECONDS);
                                long secondId = second.get(90, TimeUnit.SECONDS);
                                assertTrue((firstId == -1) != (secondId == -1));
                                following = Math.max(firstId, secondId);
                        }
                        double elapsed = (System.nanoTime() - start) / 1_000_000.0;
                        assertEquals(2L, jdbc.queryForObject("SELECT COUNT(*) FROM career_seasons WHERE club_id = ?", Long.class, club));
                        assertEquals(divisions.subList(1, 5), foreignLeagues.findDivisions(club, season));
                        assertTrue(foreignLeagues.findDivisions(club, following).isEmpty());
                        long matches = jdbc.queryForObject("""
                                SELECT COUNT(*) FROM career_fixtures WHERE season_id = ? AND foreign_fixture
                                """, Long.class, season);
                        long performances = jdbc.queryForObject("""
                                SELECT COUNT(*) FROM career_match_performances p
                                JOIN career_fixtures f ON f.id = p.fixture_id WHERE f.season_id = ? AND f.foreign_fixture
                                """, Long.class, season);
                        assertEquals(1446, matches);
                        assertEquals(31812, performances);
                        assertTrue(calendar.findFirstPlayerMatch(season).isEmpty());
                        assertTrue(calendar.findFirstPlayerMatch(following).isPresent());
                        assertEquals(prepared, mockMvc.perform(get(reportPath).with(user(email)))
                                .andReturn().getResponse().getContentAsString());
                        assertEquals(1, ballonOrCount(season));
                        assertTrue(jdbc.queryForObject("""
                                SELECT EXISTS (SELECT 1 FROM career_player_awards award
                                    JOIN career_competition_participants p ON p.team_id = award.winner_team_id
                                    JOIN career_competitions c ON c.id = p.competition_id
                                    WHERE award.season_id = ? AND award.distinction = 'ballon-or'
                                        AND c.foreign_league_id IS NOT NULL)
                                """, Boolean.class, season));
                        assertEquals(1L, jdbc.queryForObject("""
                                SELECT COUNT(*) FROM club_news WHERE club_id = ? AND event_key = ?
                                """, Long.class, club, "season:" + season + ":ALL:ballon-or:" + SEASON_START));
                        var publishedNews = json.readTree(mockMvc.perform(get(newsPath).with(user(email)))
                                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
                        var publishedAwards = publishedNews.valueStream().filter(article -> article.has("ballonOr")).toList();
                        assertEquals(1, publishedAwards.size());
                        var publishedAward = publishedAwards.getFirst().get("ballonOr");
                        assertEquals(season, publishedAward.get("seasonId").asLong());
                        assertEquals(SEASON_START.toString(), publishedAward.get("startsOn").asString());
                        assertEquals(json.readTree(prepared).get("ballonOr").get("snapshot"), publishedAward.get("snapshot"));
                        assertFalse(publishedAward.has("clubPaths"));
                        assertEquals(matches, jdbc.queryForObject("""
                                SELECT COUNT(*) FROM career_fixtures WHERE season_id = ? AND foreign_fixture
                                """, Long.class, season));
                        var winners = new java.util.HashMap<Long, Long>();
                        for (long division : divisions.subList(1, 5)) {
                                winners.put(division, foreignSimulator.findStandings(club, season, division).getFirst().clubId());
                        }
                        long leagueWinner = calendar.findPilotLeagueStandings(season).getFirst().teamId();
                        long cupWinner = jdbc.queryForObject("""
                                SELECT home_team_id FROM career_fixtures
                                WHERE season_id = ? AND round_no = 3 AND cup_slot = 1
                                """, Long.class, season);
                        long readStarted = System.nanoTime();
                        var eligible = internationalBallonOr.candidates(club, season, leagueWinner, cupWinner, winners).orElseThrow();
                        long readFinished = System.nanoTime();
                        var podium = InternationalBallonOr.rank(eligible).subList(0, 3);
                        long ranked = System.nanoTime();
                        assertEquals(1, podiums.capture(season, podium.subList(0, 1)).podium().size());
                        assertEquals(2, podiums.capture(season, podium.subList(0, 2)).podium().size());
                        assertEquals(podium.getFirst().entry().number(), jdbc.queryForObject("""
                                SELECT winner_player_number FROM career_player_awards
                                WHERE season_id = ? AND distinction = 'ballon-or'
                                """, Long.class, season));
                        String description = jdbc.queryForObject("""
                                SELECT description FROM club_news WHERE club_id = ? AND event_key = ?
                                """, String.class, club, "season:" + season + ":ALL:ballon-or:" + SEASON_START);
                        assertTrue(description.contains(podium.getFirst().entry().name()));
                        assertEquals(podium.getLast().entry().name(),
                                publishedAward.get("snapshot").get("podium").get(2).get("name").asString());
                        assertTrue(internationalBallonOr.candidates(club, following, leagueWinner, cupWinner, winners).isEmpty());
                        assertTrue(internationalBallonOr.candidates(-1, season, leagueWinner, cupWinner, winners).isEmpty());
                        long domesticFixture = jdbc.queryForObject("""
                                SELECT MIN(id) FROM career_fixtures WHERE season_id = ? AND NOT foreign_fixture
                                """, Long.class, season);
                        var probe = (java.util.function.Consumer<Runnable>) check -> transaction.executeWithoutResult(status -> {
                                check.run();
                                status.setRollbackOnly();
                        });
                        var frozen = podiums.find(club, season);
                        probe.accept(() -> {
                                jdbc.update("""
                                        UPDATE players p SET name = 'Catalogue modifié', overall_rating = 12
                                        WHERE p.id = (
                                            SELECT catalog_player_id FROM career_opponent_players WHERE id = ?
                                        )
                                        """, frozen.snapshot().podium().getFirst().playerNumber());
                                jdbc.update("DELETE FROM career_opponent_players WHERE id = ?",
                                        frozen.snapshot().podium().getFirst().playerNumber());
                                assertEquals(frozen, podiums.find(club, season));
                        });
                        probe.accept(() -> {
                                jdbc.update("DELETE FROM career_match_performances WHERE fixture_id = ?", domesticFixture);
                                assertThrows(InternationalBallonOrRepository.InconsistentAwardDataException.class, () ->
                                        internationalBallonOr.candidates(club, season, leagueWinner, cupWinner, winners));
                                jdbc.update("UPDATE career_match_coverage SET complete = FALSE WHERE fixture_id = ?", domesticFixture);
                                assertTrue(internationalBallonOr.candidates(club, season, leagueWinner, cupWinner, winners).isEmpty());
                        });
                        probe.accept(() -> {
                                jdbc.update("UPDATE career_match_performances SET goals = goals + 1 WHERE fixture_id = ?",
                                        domesticFixture);
                                assertThrows(InternationalBallonOrRepository.InconsistentAwardDataException.class, () ->
                                        internationalBallonOr.candidates(club, season, leagueWinner, cupWinner, winners));
                        });
                        probe.accept(() -> {
                                jdbc.update("""
                                        DELETE FROM career_fixtures WHERE id = (
                                            SELECT MIN(id) FROM career_fixtures WHERE season_id = ? AND foreign_fixture
                                        )
                                        """, season);
                                assertThrows(InternationalBallonOrRepository.InconsistentAwardDataException.class, () ->
                                        internationalBallonOr.candidates(club, season, leagueWinner, cupWinner, winners));
                        });
                        probe.accept(() -> {
                                jdbc.update("""
                                        DELETE FROM career_competitions WHERE season_id = ? AND foreign_league_id = ?
                                        """, season, divisions.getLast());
                                assertTrue(internationalBallonOr.candidates(club, season, leagueWinner, cupWinner, winners).isEmpty());
                        });
                        transaction.executeWithoutResult(status -> {
                                jdbc.update("""
                                        DELETE FROM career_match_coverage WHERE fixture_id = (
                                            SELECT MIN(id) FROM career_fixtures WHERE season_id = ? AND NOT foreign_fixture
                                        )
                                        """, season);
                                assertTrue(internationalBallonOr.candidates(club, season, leagueWinner, cupWinner, winners).isEmpty());
                                competitionJournal.publishInternationalBallonOr(
                                        club, season, SEASON_START, SEASON_START.plusYears(1));
                                assertEquals(1, ballonOrCount(season));
                                status.setRollbackOnly();
                        });
                        System.out.printf("PERF-05B %d candidats, %d relevés, lecture et agrégation %.1f ms, classement %.1f ms%n",
                                eligible.size(), performances + 63 * 22, (readFinished - readStarted) / 1_000_000.0,
                                (ranked - readFinished) / 1_000_000.0);
                        System.out.printf("PERF-02C transition avec commit et requête concurrente, Europe désactivée,"
                                + " %d matchs, %d relevés: %.1f ms%n", matches, performances, elapsed);
                } finally {
                        transaction.executeWithoutResult(status -> {
                                jdbc.update("""
                                        DELETE FROM career_player_awards
                                        WHERE season_id IN (SELECT id FROM career_seasons WHERE club_id = ?)
                                        """, club);
                                jdbc.update("""
                                        DELETE FROM career_fixtures
                                        WHERE season_id IN (SELECT id FROM career_seasons WHERE club_id = ?)
                                        """, club);
                                jdbc.update("DELETE FROM users WHERE id = (SELECT user_id FROM clubs WHERE id = ?)", club);
                                for (long division : divisions) {
                                        jdbc.update("""
                                                DELETE FROM players WHERE real_club_id IN (SELECT id FROM real_clubs WHERE league_id = ?)
                                                """, division);
                                        jdbc.update("DELETE FROM real_clubs WHERE league_id = ?", division);
                                        jdbc.update("DELETE FROM leagues WHERE id = ?", division);
                                }
                        });
                }
        }

        private int ballonOrCount(long season) {
                return jdbc.queryForObject("""
                        SELECT COUNT(*) FROM career_player_awards WHERE season_id = ? AND distinction = 'ballon-or'
                        """, Integer.class, season);
        }

        @Test
        void simulatesFourFullForeignLeaguesAndReusesTheirOfficialResults() {
                long season = createSeason("foreign-full-simulation");
                long club = ownerOf(season);
                long domestic = createForeignLeague("France");
                long england = createForeignLeague("Angleterre");
                long germany = createForeignLeague("Allemagne");
                long spain = createForeignLeague("Espagne");
                long italy = createForeignLeague("Italie");
                var leagues = List.of(england, germany, spain, italy);
                for (long league : leagues) {
                        int size = league == germany ? 18 : 20;
                        for (int index = 0; index < size; index++) {
                                addSyntheticForeignRoster(league, index);
                        }
                }

                assertEquals(leagues, foreignSimulator.foreignDivisions(club, season));
                assertThrows(IllegalArgumentException.class, () -> foreignSimulator.simulate(club, season, domestic, 42));
                long simulationNanos = 0;
                long replayNanos = 0;
                long reconstructionNanos = 0;
                int fixtures = 0;
                int performances = 0;
                for (long league : leagues) {
                        long started = System.nanoTime();
                        var standings = foreignSimulator.simulate(club, season, league, 42);
                        long simulation = System.nanoTime() - started;
                        simulationNanos += simulation;
                        started = System.nanoTime();
                        assertEquals(standings, foreignSimulator.findStandings(club, season, league));
                        reconstructionNanos += System.nanoTime() - started;
                        started = System.nanoTime();
                        assertEquals(standings, foreignSimulator.simulate(club, season, league, 99));
                        replayNanos += System.nanoTime() - started;

                        var results = foreignLeagues.findResults(club, season, league);
                        var stats = foreignLeagues.findPerformances(club, season, league);
                        int size = league == germany ? 18 : 20;
                        assertEquals(size * (size - 1), results.size());
                        assertEquals(size, standings.size());
                        assertTrue(standings.stream().allMatch(row -> row.played() == 2 * (size - 1)));
                        assertEquals(results.size() * 22, stats.size());
                        int goals = standings.stream().mapToInt(ForeignLeagueTable.Standing::goalsFor).sum();
                        int wins = standings.stream().mapToInt(ForeignLeagueTable.Standing::wins).sum();
                        assertEquals(goals, standings.stream().mapToInt(ForeignLeagueTable.Standing::goalsAgainst).sum());
                        assertEquals(goals, stats.stream().mapToInt(row -> row.player().goals()).sum());
                        assertEquals(wins, standings.stream().mapToInt(ForeignLeagueTable.Standing::losses).sum());
                        assertEquals(3 * wins + 2 * (results.size() - wins),
                                standings.stream().mapToInt(ForeignLeagueTable.Standing::points).sum());
                        fixtures += results.size();
                        performances += stats.size();
                        System.out.printf("PERF-02B %d clubs, %d matches, simulation %.1f ms%n",
                                size, results.size(), simulation / 1_000_000.0);
                }
                assertEquals(1446, fixtures);
                assertEquals(31812, performances);
                assertTrue(calendar.findFirstPlayerMatch(season).isEmpty());
                assertEquals(4L, jdbc.queryForObject("""
                                SELECT COUNT(*) FROM career_competitions
                                WHERE season_id = ? AND foreign_league_id IS NOT NULL
                                """, Long.class, season));
                System.out.printf("PERF-02B %d matches, %d performances, simulation %.1f ms,"
                                + " reconstruction %.1f ms, replay %.1f ms%n",
                        fixtures, performances, simulationNanos / 1_000_000.0,
                        reconstructionNanos / 1_000_000.0, replayNanos / 1_000_000.0);

                // A failed integrity check must surface when retrieving or retrying an existing edition.
                var damaged = foreignLeagues.findPerformances(club, season, england).getFirst();
                jdbc.update("""
                                DELETE FROM career_match_performances WHERE fixture_id = ? AND team_id = ? AND player_number = ?
                                """, damaged.fixture(), damaged.team(), damaged.player().number());
                assertThrows(IllegalStateException.class, () -> foreignSimulator.simulate(club, season, england, 42));
        }

        private long addSyntheticForeignRoster(long league, int index) {
                long real = jdbc.queryForObject("""
                                INSERT INTO real_clubs (name, league_id) VALUES (?, ?) RETURNING id
                                """, Long.class, "Club " + index, league);
                jdbc.update("""
                                INSERT INTO players (name, position, overall_rating, real_club_id)
                                SELECT 'Joueur ' || seq, CASE WHEN seq IN (1, 12) THEN 'G' ELSE 'BU' END,
                                    68 + MOD(seq + ?, 18), ?
                                FROM GENERATE_SERIES(1, 25) seq
                                """, index, real);
                return real;
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void rollsBackPreparedTeamsWhenAnEligibleSnapshotCannotFieldAnEleven() {
                var transaction = new TransactionTemplate(transactions);
                long[] ids = transaction.execute(status -> {
                        long season = createSeason("foreign-bad-snapshot");
                        long club = ownerOf(season);
                        long france = createForeignLeague("France");
                        long england = createForeignLeague("Angleterre");
                        long germany = createForeignLeague("Allemagne");
                        long spain = createForeignLeague("Espagne");
                        long italy = createForeignLeague("Italie");
                        long valid = addSyntheticForeignRoster(england, 1);
                        long invalid = addSyntheticForeignRoster(england, 2);
                        jdbc.update("INSERT INTO career_opponent_rosters VALUES (?, ?, 'Snapshot incomplet')", club, invalid);
                        jdbc.update("""
                                        INSERT INTO career_opponent_players
                                            (career_club_id, real_club_id, catalog_player_id, player_name, natural_position, overall_rating)
                                        SELECT ?, ?, id, name, position, overall_rating FROM players
                                        WHERE real_club_id = ? AND position <> 'G' ORDER BY id LIMIT 1
                                        """, club, invalid, invalid);
                        return new long[]{season, club, england, valid, france, germany, spain, italy};
                });
                try {
                        var failure = assertThrows(IllegalStateException.class,
                                () -> foreignSimulator.simulate(ids[1], ids[0], ids[2], 42));
                        assertTrue(failure.getMessage().contains("Snapshot inutilisable"));
                        assertFalse(foreignLeagues.exists(ids[1], ids[0], ids[2]));
                        assertEquals(0L, jdbc.queryForObject(
                                "SELECT COUNT(*) FROM career_teams WHERE season_id = ?", Long.class, ids[0]));
                        assertEquals(0L, jdbc.queryForObject("""
                                        SELECT COUNT(*) FROM career_opponent_rosters WHERE career_club_id = ? AND real_club_id = ?
                                        """, Long.class, ids[1], ids[3]));

                        assertThrows(UnexpectedRollbackException.class, () -> transaction.executeWithoutResult(status -> {
                                long player = jdbc.queryForObject("""
                                                SELECT MIN(id) FROM players WHERE real_club_id = ?
                                                """, Long.class, ids[3]);
                                var home = foreignSide(ids[0], ids[2], player, "Domicile", 0);
                                int validRows = CareerMatchPerformanceRepository.INSERT_BATCH_SIZE / 2;
                                var results = IntStream.rangeClosed(0, validRows).mapToObj(index -> {
                                        var away = foreignSide(ids[0], ids[2], player, "Extérieur " + index, 0);
                                        var side = index < validRows ? away : new CareerForeignLeagueRepository.Side(
                                                        away.team(), 0, List.of(away.players().getFirst(), away.players().getFirst()));
                                        return new CareerForeignLeagueRepository.Result(index + 1,
                                                        SEASON_START.plusDays(index), home, side);
                                }).toList();
                                // The first complete insert succeeds before the duplicate in the last partial batch.
                                assertThrows(DataIntegrityViolationException.class, () -> foreignLeagues.insert(
                                                ids[1], ids[0], ids[2], results));
                        }));
                        assertFalse(foreignLeagues.exists(ids[1], ids[0], ids[2]));
                        assertTrue(foreignLeagues.findResults(ids[1], ids[0], ids[2]).isEmpty());
                        assertTrue(foreignLeagues.findPerformances(ids[1], ids[0], ids[2]).isEmpty());
                } finally {
                        jdbc.update("DELETE FROM users WHERE id = (SELECT user_id FROM clubs WHERE id = ?)", ids[1]);
                        jdbc.update("""
                                        DELETE FROM players WHERE real_club_id IN (SELECT id FROM real_clubs WHERE league_id = ?)
                                        """, ids[2]);
                        jdbc.update("DELETE FROM real_clubs WHERE league_id = ?", ids[2]);
                        jdbc.update("DELETE FROM leagues WHERE id IN (?, ?, ?, ?, ?)",
                                ids[2], ids[4], ids[5], ids[6], ids[7]);
                }
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void upgradesAUsedV35CareerWithoutRewritingItsHistory() {
                var migration = Flyway.configure()
                                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                                .schemas("legacy_foreign_test").locations("classpath:db/migration");
                migration.target("35").load().migrate();
                var legacySource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
                                postgres.getPassword());
                legacySource.setSchema("legacy_foreign_test");
                var legacy = new JdbcTemplate(legacySource);
                legacy.execute("""
                                INSERT INTO legacy_foreign_test.users (username, email, password_hash)
                                VALUES ('legacy', 'legacy@test.fr', 'test');
                                INSERT INTO legacy_foreign_test.clubs (user_id, name, stadium_name, city, country, home_kit_id)
                                VALUES (1, 'Coach', 'Stade', 'Montpellier', 'France', 'classique');
                                INSERT INTO legacy_foreign_test.club_kits VALUES (1, 'classique', '#006341', '#F6F0DC', '#F4BB36');
                                INSERT INTO legacy_foreign_test.career_seasons (club_id, starts_on)
                                VALUES (1, DATE '2026-08-15');
                                INSERT INTO legacy_foreign_test.career_competitions (season_id, code, name)
                                VALUES (1, 'PILOT_LEAGUE', 'Championnat');
                                INSERT INTO legacy_foreign_test.career_teams (season_id, name, player_controlled)
                                VALUES (1, 'Coach', TRUE), (1, 'Rival', FALSE);
                                INSERT INTO legacy_foreign_test.career_fixtures
                                    (season_id, competition_id, round_no, scheduled_on, home_team_id, away_team_id,
                                     home_goals, away_goals)
                                VALUES (1, 1, 1, DATE '2026-08-15', 1, 2, 1, 0);
                                INSERT INTO legacy_foreign_test.career_match_coverage VALUES (1, 'LIVE', TRUE);
                                INSERT INTO legacy_foreign_test.career_match_performances
                                VALUES (1, 1, 1, 'Buteur', 'BU', 90, 1, NULL);
                                INSERT INTO legacy_foreign_test.career_player_awards
                                VALUES (1, 'PILOT_LEAGUE', 'TOP_SCORER', DATE '2026-08-15', DATE '2026-08-15',
                                        1, 1, 'Buteur', 'Coach', 'BU', 1, 1, 0, 4)
                                """);
                migration.target("36").load().migrate();
                migration.target("37").load().migrate();
                assertEquals(1L, legacy.queryForObject("""
                                SELECT COUNT(*) FROM legacy_foreign_test.career_fixtures f
                                JOIN legacy_foreign_test.career_competitions c ON c.id = f.competition_id
                                JOIN legacy_foreign_test.career_match_coverage cv ON cv.fixture_id = f.id
                                JOIN legacy_foreign_test.career_match_performances p ON p.fixture_id = f.id
                                JOIN legacy_foreign_test.career_player_awards a ON a.season_id = f.season_id
                                WHERE NOT f.foreign_fixture AND c.foreign_league_id IS NULL AND c.calendar_enabled
                                  AND a.ballon_or_snapshot IS NULL
                                  AND f.home_goals = 1 AND cv.source = 'LIVE' AND p.goals = 1 AND a.winner_name = 'Buteur'
                                """, Long.class));
        }

        @Test
        void storesForeignResultsAndSnapshotPerformancesOutsideThePlayableCalendar() {
                long season = createSeason("foreign-leagues");
                long club = ownerOf(season);
                long otherSeason = createSeason("foreign-other");
                long england = createForeignLeague("Angleterre");
                long spain = createForeignLeague("Espagne");
                long catalogPlayer = players.saveAndFlush(new Player("Joueur commun", "BU", (short) 80)).getId();
                var home = foreignSide(season, england, catalogPlayer, "A", 2);
                var away = foreignSide(season, england, catalogPlayer, "B", 0);
                var spanishHome = foreignSide(season, spain, catalogPlayer, "C", 0);
                var spanishAway = foreignSide(season, spain, catalogPlayer, "D", 0);

                long league = createCompetition(season);
                long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe");
                long own = createTeam(season, "Coach FC", true);
                long rival = createTeam(season, "Adversaire", false);
                long domestic = scorerFixture(season, league, 1, own, rival, 3, 0, true);
                scorerPerformance(domestic, own, catalogPlayer, 90, 3);
                long finalFixture = scorerFixture(season, cup, 3, own, rival, 1, 0, true);
                jdbc.update("UPDATE career_fixtures SET cup_slot = 1 WHERE id = ?", finalFixture);
                var lastDate = calendar.findSeasonLastPlayedDate(season);
                var recruitmentDate = calendar.findRecruitmentDate(club);
                var awardPeriod = careerAwards.period(season, null, SEASON_START, SEASON_START.plusYears(1));
                assertTrue(calendar.isSeasonCompleted(season));

                var date = SEASON_START.plusMonths(8);
                foreignLeagues.insert(club, season, england, List.of(
                                new CareerForeignLeagueRepository.Result(1, date, home, away),
                                new CareerForeignLeagueRepository.Result(2, date.plusDays(7), away, home)));
                foreignLeagues.insert(club, season, spain, List.of(
                                new CareerForeignLeagueRepository.Result(1, date, spanishHome, spanishAway)));
                long otherClub = ownerOf(otherSeason);
                var otherHome = foreignSide(otherSeason, england, catalogPlayer, "E", 0);
                var otherAway = foreignSide(otherSeason, england, catalogPlayer, "F", 1);
                foreignLeagues.insert(otherClub, otherSeason, england, List.of(
                                new CareerForeignLeagueRepository.Result(1, date, otherHome, otherAway)));

                var english = foreignLeagues.findResults(club, season, england);
                assertEquals(2, english.size());
                assertEquals(english.getFirst().home(), english.getLast().away());
                assertEquals(2, english.getFirst().homeGoals());
                assertTrue(english.stream().allMatch(result -> result.complete() && result.source().equals("FOREIGN")));
                assertEquals(1, foreignLeagues.findResults(club, season, spain).size());
                assertTrue(foreignLeagues.exists(club, season, england));
                assertTrue(foreignLeagues.findResults(otherClub, season, england).isEmpty());
                assertEquals(1, foreignLeagues.findResults(otherClub, otherSeason, england).getFirst().awayGoals());
                var performances = foreignLeagues.findPerformances(club, season, england);
                assertEquals(4, performances.size());
                assertNotEquals(home.players().getFirst().number(), away.players().getFirst().number());
                assertEquals(home.players().getFirst(), performances.getFirst().player());
                assertEquals(lastDate, calendar.findSeasonLastPlayedDate(season));
                assertEquals(recruitmentDate, calendar.findRecruitmentDate(club));
                assertEquals(awardPeriod, careerAwards.period(season, null, SEASON_START, SEASON_START.plusYears(1)));
                assertTrue(calendar.isSeasonCompleted(season));
                assertEquals(1, calendar.findLeagueMatches(season).size());
                assertEquals(3L, matchPerformances.findScorers(club, season, "PILOT_LEAGUE")
                                .orElseThrow().scorers().getFirst().goals());
                assertTrue(calendar.findFirstPlayerMatch(season).isEmpty());
                assertTrue(calendar.findPlayerMatchesInMonth(season, java.time.YearMonth.from(date)).isEmpty());
                jdbc.update("DELETE FROM career_opponent_players WHERE id = ?", home.players().getFirst().number());
                assertEquals(performances, foreignLeagues.findPerformances(club, season, england));
                long laterSeason = jdbc.queryForObject("""
                                INSERT INTO career_seasons (club_id, starts_on) VALUES (?, ?) RETURNING id
                                """, Long.class, club, SEASON_START.plusYears(1));
                assertTrue(foreignLeagues.findPerformances(club, laterSeason, england).isEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"career", "season", "league", "snapshot", "duplicate-player", "minutes", "score"})
        void rejectsInconsistentForeignResults(String defect) {
                long season = createSeason("foreign-invalid");
                long club = ownerOf(season);
                long league = createForeignLeague("Allemagne");
                long player = players.saveAndFlush(new Player("Joueur", "BU", (short) 80)).getId();
                var home = foreignSide(season, league, player, "A", 0);
                var away = switch (defect) {
                        case "career" -> foreignSide(createSeason("foreign-invalid-other"), league, player, "B", 0);
                        case "season" -> foreignSide(jdbc.queryForObject("""
                                        INSERT INTO career_seasons (club_id, starts_on) VALUES (?, ?) RETURNING id
                                        """, Long.class, club, SEASON_START.plusYears(1)), league, player, "B", 0);
                        case "league" -> foreignSide(season, createForeignLeague("Espagne"), player, "B", 0);
                        default -> foreignSide(season, league, player, "B", 0);
                };
                var entry = away.players().getFirst();
                var invalid = switch (defect) {
                        case "snapshot" -> new CareerForeignLeagueRepository.Side(away.team(), 0, home.players());
                        case "duplicate-player" -> new CareerForeignLeagueRepository.Side(away.team(), 0, List.of(entry, entry));
                        case "minutes" -> new CareerForeignLeagueRepository.Side(away.team(), 0, List.of(
                                        new CareerMatchPerformanceRepository.Performance(entry.number(), entry.name(),
                                                        entry.position(), 91, 0, null)));
                        case "score" -> new CareerForeignLeagueRepository.Side(away.team(), -1, List.of());
                        default -> away;
                };
                assertThrows(DataIntegrityViolationException.class, () -> foreignLeagues.insert(club, season, league,
                                List.of(new CareerForeignLeagueRepository.Result(1, SEASON_START, home, invalid))));
        }

        @Test
        void rejectsADuplicateForeignPairEvenAcrossRounds() {
                long season = createSeason("foreign-duplicate");
                long club = ownerOf(season);
                long league = createForeignLeague("Italie");
                long player = players.saveAndFlush(new Player("Joueur", "BU", (short) 80)).getId();
                var home = foreignSide(season, league, player, "A", 0);
                var away = foreignSide(season, league, player, "B", 0);
                assertThrows(DataIntegrityViolationException.class, () -> foreignLeagues.insert(club, season, league,
                                List.of(new CareerForeignLeagueRepository.Result(1, SEASON_START, home, away),
                                        new CareerForeignLeagueRepository.Result(2, SEASON_START.plusDays(7), home, away))));
        }

        private long ownerOf(long season) {
                return jdbc.queryForObject("SELECT club_id FROM career_seasons WHERE id = ?", Long.class, season);
        }

        private long createForeignLeague(String country) {
                return jdbc.queryForObject("""
                                INSERT INTO leagues (name, country, division_level) VALUES (?, ?, 1) RETURNING id
                                """, Long.class, country, country);
        }

        private CareerForeignLeagueRepository.Side foreignSide(long season, long league, long player,
                        String name, int goals) {
                long club = ownerOf(season);
                long real = jdbc.queryForObject("""
                                INSERT INTO real_clubs (name, league_id) VALUES (?, ?) RETURNING id
                                """, Long.class, name, league);
                jdbc.update("INSERT INTO career_opponent_rosters VALUES (?, ?, ?)", club, real, name);
                long snapshot = jdbc.queryForObject("""
                                INSERT INTO career_opponent_players
                                    (career_club_id, real_club_id, catalog_player_id, player_name, natural_position, overall_rating)
                                VALUES (?, ?, ?, 'Joueur', 'BU', 80) RETURNING id
                                """, Long.class, club, real, player);
                long team = jdbc.queryForObject("""
                                INSERT INTO career_teams (season_id, name, opponent_career_club_id, real_club_id)
                                VALUES (?, ?, ?, ?) RETURNING id
                                """, Long.class, season, name, club, real);
                return new CareerForeignLeagueRepository.Side(team, goals, List.of(
                                new CareerMatchPerformanceRepository.Performance(snapshot, "Joueur", "BU", 90, goals, null)));
        }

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
                                () -> insertFixture(seasonId, competitionId, 1, SEASON_START, homeTeamId,
                                                foreignTeamId));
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
                long cupId = findNationalCupId(first.seasonId());
                var quarters = calendar.findNationalCupRound(first.seasonId(), cupId, 1);

                var second = seasonService.initializePilotSeason(email);

                assertEquals(4, quarters.size());
                assertTrue(quarters.stream()
                                .allMatch(match -> match.scheduledOn().equals(LocalDate.of(2026, 9, 9))));
                assertEquals(quarters, calendar.findNationalCupRound(second.seasonId(), cupId, 1));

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
                assertEquals(2L, competitionCount);
                assertEquals(60L, fixtureCount);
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

                mockMvc.perform(get(endpoint + "/features"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.championsLeagueEnabled").value(false));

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

                mockMvc.perform(get(endpoint + "/league-matches"))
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

                mockMvc.perform(get(endpoint + "/league-matches"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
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

                mockMvc.perform(get(endpoint + "/league-matches"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(56))
                                .andExpect(jsonPath("$[3].round").value(1))
                                .andExpect(jsonPath("$[4].round").value(2))
                                .andExpect(jsonPath("$[?(@.playerAtHome == false && @.playerAtAway == false)]").value(org.hamcrest.Matchers.hasSize(42)))
                                .andExpect(jsonPath("$[?(@.competitionCode != 'PILOT_LEAGUE')]").isEmpty());
                mockMvc.perform(get(endpoint + "/matches").param("month", "2026-09"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(5))
                                .andExpect(jsonPath("$[0].scheduledOn").value("2026-09-05"))
                                .andExpect(jsonPath("$[1].scheduledOn").value("2026-09-09"))
                                .andExpect(jsonPath("$[1].competitionCode").value("NATIONAL_CUP"));

                mockMvc.perform(get(endpoint + "/matches").param("month", "2026-13"))
                                .andExpect(status().isBadRequest());
        }

        @Test
        @WithMockUser(username = "calendar-scores@test.fr")
        void playedMatchesStayInTheCalendarAndTheNextMatchAdvances() throws Exception {
                String email = "calendar-scores@test.fr";
                User owner = users.saveAndFlush(
                                new User("calendar-scores", email, "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

                long seasonId = seasonService.initializePilotSeason(email).seasonId();
                String endpoint = "/api/clubs/me/calendar";

                mockMvc.perform(get(endpoint + "/next-match"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.round").value(1));

                // On fixe les scores en base pour tester le calendrier sans moteur de
                // simulation.
                int updatedFixtures = jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = 0, away_goals = 0
                                WHERE season_id = ? AND round_no = 1 AND cup_slot IS NULL
                                """, seasonId);

                assertEquals(4, updatedFixtures);

                mockMvc.perform(get(endpoint + "/next-match"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.round").value(2))
                                .andExpect(jsonPath("$.scheduledOn").value("2026-08-22"));

                mockMvc.perform(get(endpoint + "/matches").param("month", "2026-08"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(3))
                                .andExpect(jsonPath("$[0].round").value(1))
                                .andExpect(jsonPath("$[0].scheduledOn").value("2026-08-15"))
                                .andExpect(jsonPath("$[0].homeGoals").value(0))
                                .andExpect(jsonPath("$[0].awayGoals").value(0))
                                .andExpect(jsonPath("$[1].round").value(2))
                                .andExpect(jsonPath("$[1].homeGoals").value(org.hamcrest.Matchers.nullValue()))
                                .andExpect(jsonPath("$[1].awayGoals").value(org.hamcrest.Matchers.nullValue()));
        }

        @Test
        void rejectsAPartialScore() {
                long seasonId = createSeasonWithPendingFixture("partial-score");

                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = 1
                                WHERE season_id = ?
                                """, seasonId));
        }

        @Test
        void rejectsANegativeScore() {
                long seasonId = createSeasonWithPendingFixture("negative-score");

                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = 1, away_goals = -1
                                WHERE season_id = ?
                                """, seasonId));
        }

        private long createSeasonWithPendingFixture(String key) {
                long seasonId = createSeason(key);
                long competitionId = createCompetition(seasonId);
                long homeTeamId = createTeam(seasonId, "Club du joueur", true);
                long awayTeamId = createTeam(seasonId, "Adversaire", false);

                insertFixture(seasonId, competitionId, 1, SEASON_START, homeTeamId, awayTeamId);

                return seasonId;
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void concurrentCallsPlayTheRoundOnlyOnceAndAdvanceToRoundTwo() throws Exception {
                String email = "calendar-concurrent-play@test.fr";
                User owner = users.saveAndFlush(
                                new User("calendar-concurrent-play", email, "hashedPassword"));

                createPlayableClub(owner, "calendar-concurrent-play");
                long club = clubs.findByOwner_Email(email).orElseThrow().getId();
                assertEquals(0L, supportersCount(club));
                assertEconomy(club, 0, 0);

                long seasonId = seasonService.initializePilotSeason(email).seasonId();
                long matchId = calendar.findFirstPlayerMatch(seasonId).orElseThrow().matchId();

                var start = new CyclicBarrier(2);
                var executor = Executors.newFixedThreadPool(2);
                boolean atHome = calendar.findPlayablePlayerFixture(club, matchId).orElseThrow().playerAtHome();
                var target = AopTestUtils.getUltimateTargetObject(simulationService);
                var original = ReflectionTestUtils.getField(target, "scoreSimulator");
                var fixed = mock(MatchScoreSimulator.class);
                when(fixed.simulate(anyDouble(), anyDouble(), any())).thenReturn(
                                atHome ? new MatchScoreSimulator.Score(1, 0) : new MatchScoreSimulator.Score(0, 1));
                ReflectionTestUtils.setField(target, "scoreSimulator", fixed);

                try {
                        Callable<CareerMatchSimulationService.MatchResult> play = () -> {
                                start.await(10, TimeUnit.SECONDS);
                                return simulationService.playMatch(email, matchId);
                        };

                        var firstCall = executor.submit(play);
                        var secondCall = executor.submit(play);

                        var first = firstCall.get(20, TimeUnit.SECONDS);
                        var second = secondCall.get(20, TimeUnit.SECONDS);

                        assertEquals(first, second);
                        assertEquals(matchId, first.matchId());
                        assertEquals(1, first.round());

                        long playedFixtures = jdbc.queryForObject("""
                                        SELECT COUNT(*)
                                        FROM career_fixtures
                                        WHERE season_id = ?
                                          AND home_goals IS NOT NULL
                                          AND away_goals IS NOT NULL
                                        """, Long.class, seasonId);

                        assertEquals(4L, playedFixtures);
                        assertEconomy(club, 25, 1);
                        assertEquals(1L, jdbc.queryForObject("""
                                        SELECT COUNT(*) FROM club_supporter_events WHERE club_id = ? AND fixture_id = ?
                                        """, Long.class, club, matchId));
                        assertEquals(supportersCount(club), jdbc.queryForObject("""
                                        SELECT GREATEST(requested_delta, 0) FROM club_supporter_events
                                        WHERE club_id = ? AND fixture_id = ?
                                        """, Long.class, club, matchId));
                        assertEquals(2, calendar.findFirstPlayerMatch(seasonId).orElseThrow().round());
                } finally {
                        executor.shutdownNow();
                        ReflectionTestUtils.setField(target, "scoreSimulator", original);
                }
        }

        @Test
        void refusesToPlayRoundTwoBeforeRoundOne() {
                String email = "calendar-skip-round@test.fr";
                User owner = users.saveAndFlush(
                                new User("calendar-skip-round", email, "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

                long seasonId = seasonService.initializePilotSeason(email).seasonId();

                long roundTwoMatchId = calendar.findPlayerMatchesInMonth(
                                seasonId, java.time.YearMonth.of(2026, 8))
                                .stream()
                                .filter(match -> match.round() == 2)
                                .findFirst()
                                .orElseThrow()
                                .matchId();

                assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                                () -> simulationService.playMatch(email, roundTwoMatchId));
        }

        @Test
        @WithMockUser(username = "calendar-play-api@test.fr")
        void playsTheNextMatchAndReturnsTheSameResultOnRetry() throws Exception {
                String email = "calendar-play-api@test.fr";
                User owner = users.saveAndFlush(
                                new User("calendar-play-api", email, "hashedPassword"));

                createPlayableClub(owner, "calendar-play-api");

                long seasonId = seasonService.initializePilotSeason(email).seasonId();
                long matchId = calendar.findFirstPlayerMatch(seasonId).orElseThrow().matchId();

                String endpoint = "/api/clubs/me/calendar";
                String playUrl = endpoint + "/matches/" + matchId + "/play";

                mockMvc.perform(post(playUrl))
                                .andExpect(status().isForbidden());

                String firstResult = mockMvc.perform(post(playUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.matchId").value(matchId))
                                .andExpect(jsonPath("$.round").value(1))
                                .andExpect(jsonPath("$.homeGoals").isNumber())
                                .andExpect(jsonPath("$.awayGoals").isNumber())
                                .andReturn().getResponse().getContentAsString();

                String repeatedResult = mockMvc.perform(post(playUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andReturn().getResponse().getContentAsString();

                assertEquals(firstResult, repeatedResult);
                assertPublishedMatchNews(
                                email,
                                matchId,
                                firstResult);
                mockMvc.perform(get(endpoint + "/next-match"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.round").value(2));
        }

        @Test
        void preservesQuickScorerWhenFinishedLiveSessionHasTheSameScore() throws Exception {
                assertFirstMatchPublicationWins(false);
        }

        @Test
        void preservesLiveScorerWhenTheQuickEndpointIsCalledLater() throws Exception {
                assertFirstMatchPublicationWins(true);
        }

        private void assertFirstMatchPublicationWins(boolean liveFirst) throws Exception {
                String key = liveFirst ? "mixed-live-first" : "mixed-quick-first";
                String email = key + "@test.fr";
                createPlayableClub(users.saveAndFlush(new User(key, email, "hashedPassword")), key);
                long clubId = clubs.findByOwner_Email(email).orElseThrow().getId();
                long season = seasonService.initializePilotSeason(email).seasonId();
                var fixture = calendar.findFirstPlayerMatch(season).orElseThrow();
                long matchId = fixture.matchId();
                String path = "/api/clubs/me/calendar/matches/" + matchId;
                String first = liveFirst ? "/live/finish" : "/play";
                String second = liveFirst ? "/play" : "/live/finish";

                mockMvc.perform(post(path + "/live").with(user(email)).with(csrf()))
                                .andExpect(status().isOk());
                var kickoff = json.readValue(jdbc.queryForObject("""
                                SELECT kickoff::text FROM career_live_match_sessions WHERE fixture_id = ?
                                """, String.class, matchId), LiveMatchSessionService.Kickoff.class);
                var own = fixture.playerAtHome() ? kickoff.home() : kickoff.away();
                long liveScorer = own.squad().stream().mapToLong(player -> player.id())
                                .filter(id -> !own.starterIds().contains(id)).findFirst().orElseThrow();
                seedFinishedMatch(kickoff, matchId, liveScorer, 1);

                // Seule la génération du score rapide est contrôlée par le test.
                var target = AopTestUtils.getUltimateTargetObject(simulationService);
                Object original = ReflectionTestUtils.getField(target, "scoreSimulator");
                var fixed = mock(MatchScoreSimulator.class);
                when(fixed.simulate(anyDouble(), anyDouble(), any())).thenReturn(
                                new MatchScoreSimulator.Score(fixture.playerAtHome() ? 1 : 0,
                                                fixture.playerAtHome() ? 0 : 1));
                ReflectionTestUtils.setField(target, "scoreSimulator", fixed);
                try {
                        var result = mockMvc.perform(post(path + first).with(user(email)).with(csrf()))
                                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                        assertRoundPerformances(season, fixture.competitionCode(), fixture.round(), 4);
                        assertEquals(liveFirst ? "LIVE" : "QUICK", jdbc.queryForObject("""
                                        SELECT source FROM career_match_coverage WHERE fixture_id = ?
                                        """, String.class, matchId));
                        var scorers = playerMatchStats.findMatchScorers(matchId);
                        assertEquals(1, scorers.size());
                        assertEquals(1L, scorers.getFirst().goals());
                        if (liveFirst) {
                                assertEquals(liveScorer, scorers.getFirst().playerId());
                        } else {
                                assertTrue(own.starterIds().contains(scorers.getFirst().playerId()));
                                assertNotEquals(liveScorer, scorers.getFirst().playerId());
                        }

                        var articles = clubNews.findLatest(clubId, 20);
                        assertEquals(2, articles.size());
                        assertTrue(articles.stream().anyMatch(a -> a.category() == ClubNewsRepository.Category.RECORD
                                        && a.title().equals("Premier but recensé de " + scorers.getFirst().playerName())));
                        var matchArticle = articles.stream()
                                        .filter(a -> a.category() == ClubNewsRepository.Category.MATCH)
                                        .findFirst().orElseThrow();
                        assertEquals(fixture.playerAtHome() ? 1 : 0, matchArticle.score().homeGoals());
                        assertEquals(fixture.playerAtHome() ? 0 : 1, matchArticle.score().awayGoals());
                        assertEquals(liveFirst, matchArticle.description().contains("but de la victoire"));

                        for (String retry : List.of(second, first, second)) {
                                var replay = mockMvc.perform(post(path + retry).with(user(email)).with(csrf()))
                                                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
                                assertEquals(result, replay);
                        }
                        assertEquals(scorers, playerMatchStats.findMatchScorers(matchId));
                        assertEquals(articles, clubNews.findLatest(clubId, 20));

                        seedFinishedMatch(kickoff, matchId, liveScorer, 2);
                        mockMvc.perform(post(path + "/live/finish").with(user(email)).with(csrf()))
                                        .andExpect(status().isConflict());
                        assertEquals(scorers, playerMatchStats.findMatchScorers(matchId));
                        assertEquals(articles, clubNews.findLatest(clubId, 20));
                        assertRoundPerformances(season, fixture.competitionCode(), fixture.round(), 4);
                        assertEquals(result, mockMvc.perform(post(path + "/play").with(user(email)).with(csrf()))
                                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
                } finally {
                        ReflectionTestUtils.setField(target, "scoreSimulator", original);
                }
        }

        private void seedFinishedMatch(LiveMatchSessionService.Kickoff kickoff, long matchId, long scorer, int goals) {
                var side = kickoff.fixture().playerAtHome() ? LiveMatchEngine.Side.HOME : LiveMatchEngine.Side.AWAY;
                var events = IntStream.range(0, goals)
                                .mapToObj(index -> new LiveMatchEngine.Event(87 + index, side,
                                                LiveMatchEngine.EventType.GOAL, scorer, null))
                                .toList();
                seedFinishedMatchEvents(kickoff, matchId, events);
        }

        private LiveMatchEngine.State seedFinishedMatchEvents(LiveMatchSessionService.Kickoff kickoff, long matchId,
                        List<LiveMatchEngine.Event> events) {
                var state = new LiveMatchEngine.State(kickoff.endMinute(),
                                LiveMatchSessionService.toLineup(kickoff.home()),
                                LiveMatchSessionService.toLineup(kickoff.away()), events, kickoff.endMinute());
                assertEquals(1, jdbc.update("""
                                UPDATE career_live_match_sessions SET progress = CAST(? AS jsonb) WHERE fixture_id = ?
                                """, json.writeValueAsString(java.util.Map.of("seed", 7, "state", state)), matchId));
                return state;
        }

        @Test
        void persistsOpponentChangesIdenticallyAcrossAdvanceSpeedsAndKeepsThePlayersBenchUntouched() {
                String email = "opponent-substitutions@test.fr";
                createPlayableClub(users.saveAndFlush(new User("opponent-substitutions", email, "hashedPassword")),
                                "opponent-substitutions");
                long season = seasonService.initializePilotSeason(email).seasonId();
                var match = calendar.findFirstPlayerMatch(season).orElseThrow();
                long matchId = match.matchId();
                var kickoff = liveSessions.start(email, matchId);
                var home = LiveMatchSessionService.toLineup(kickoff.home());
                var away = LiveMatchSessionService.toLineup(kickoff.away());
                var opponent = match.playerAtHome() ? away : home;
                var weaker = new LiveMatchEngine.Lineup(opponent.starters().stream().map(player ->
                                new LiveMatchEngine.Player(player.id(), player.role(), 10)).toList(),
                                opponent.bench(), opponent.goalkeeperId());
                var state = new LiveMatchEngine.State(54, match.playerAtHome() ? home : weaker,
                                match.playerAtHome() ? weaker : away, List.of(), kickoff.endMinute());
                long seed = IntStream.range(0, 1000).filter(value -> {
                        long minuteSeed = value ^ (0x9E3779B97F4A7C15L * 55);
                        double initiative = new SplittableRandom(minuteSeed).nextDouble();
                        return initiative > .6 && initiative < .7
                                        && new SplittableRandom(Long.rotateLeft(minuteSeed, 29)).nextDouble() < .10;
                }).findFirst().orElseThrow();
                String starting = json.writeValueAsString(java.util.Map.of("seed", seed, "state", state));
                String store = "UPDATE career_live_match_sessions SET progress = CAST(? AS jsonb) WHERE fixture_id = ?";
                jdbc.update(store, starting, matchId);

                var at55 = liveSessions.advance(email, matchId, 55);
                var change = at55.events().getFirst();
                assertEquals("SUBSTITUTION", change.type());
                assertEquals(match.playerAtHome() ? "AWAY" : "HOME", change.side());
                assertEquals(55, change.minute());
                assertEquals(at55, liveSessions.getProgress(email, matchId));
                assertEquals(at55, liveSessions.advance(email, matchId, 55));
                var active = match.playerAtHome() ? at55.awayLineup() : at55.homeLineup();
                assertTrue(active.starterIds().contains(change.incomingPlayerId()));
                assertFalse(active.starterIds().contains(change.playerId()));
                assertEquals(5, (match.playerAtHome() ? at55.homeLineup() : at55.awayLineup()).substitutionsRemaining());
                var progressed = liveSessions.advance(email, matchId, kickoff.endMinute());
                jdbc.update(store, starting, matchId);
                assertEquals(progressed, liveSessions.advance(email, matchId, kickoff.endMinute()));
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void competingQuickAndLiveTransactionsKeepTheQuickResultWhenItLocksFirst() throws Exception {
                assertConcurrentMatchFinalization(false);
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void competingQuickAndLiveTransactionsKeepTheLiveResultWhenItLocksFirst() throws Exception {
                assertConcurrentMatchFinalization(true);
        }

        private void assertConcurrentMatchFinalization(boolean liveFirst) throws Exception {
                String key = liveFirst ? "race-live-first" : "race-quick-first";
                String email = key + "@test.fr";
                createPlayableClub(users.saveAndFlush(new User(key, email, "hashedPassword")), key);
                long club = clubs.findByOwner_Email(email).orElseThrow().getId();
                long season = seasonService.initializePilotSeason(email).seasonId();
                var match = calendar.findFirstPlayerMatch(season).orElseThrow();
                long fixture = match.matchId();
                var kickoff = liveSessions.start(email, fixture);
                var side = match.playerAtHome() ? LiveMatchEngine.Side.HOME : LiveMatchEngine.Side.AWAY;
                var own = match.playerAtHome() ? kickoff.home() : kickoff.away();
                long replacement = own.squad().stream().filter(player -> !player.position().equals("G"))
                                .mapToLong(player -> player.id()).filter(id -> !own.starterIds().contains(id))
                                .findFirst().orElseThrow();
                long outgoing = own.squad().stream().filter(player -> !player.position().equals("G"))
                                .mapToLong(player -> player.id()).filter(own.starterIds()::contains)
                                .findFirst().orElseThrow();
                seedFinishedMatchEvents(kickoff, fixture, List.of(
                                new LiveMatchEngine.Event(60, side, LiveMatchEngine.EventType.SUBSTITUTION, outgoing, replacement),
                                new LiveMatchEngine.Event(87, side, LiveMatchEngine.EventType.GOAL, replacement, null)));

                int home = match.playerAtHome() ? 1 : 0;
                int away = match.playerAtHome() ? 0 : 1;
                var target = AopTestUtils.getUltimateTargetObject(simulationService);
                var original = ReflectionTestUtils.getField(target, "scoreSimulator");
                var fixed = mock(MatchScoreSimulator.class);
                when(fixed.simulate(anyDouble(), anyDouble(), any())).thenReturn(new MatchScoreSimulator.Score(home, away));
                ReflectionTestUtils.setField(target, "scoreSimulator", fixed);
                var tx = new TransactionTemplate(transactions);
                var firstLocked = new CountDownLatch(1);
                var releaseFirst = new CountDownLatch(1);
                var secondBackend = new CompletableFuture<Integer>();
                var executor = Executors.newFixedThreadPool(2);
                try {
                        var first = executor.submit(() -> tx.execute(status -> {
                                clubs.findByOwnerEmailForUpdate(email).orElseThrow();
                                firstLocked.countDown();
                                awaitRelease(releaseFirst);
                                return finalizeMatch(email, fixture, liveFirst);
                        }));
                        awaitRelease(firstLocked);
                        var second = executor.submit(() -> tx.execute(status -> {
                                secondBackend.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                                return finalizeMatch(email, fixture, !liveFirst);
                        }));
                        int waitingBackend = secondBackend.get(10, TimeUnit.SECONDS);
                        assertBackendIsBlocked(waitingBackend);
                        releaseFirst.countDown();
                        assertEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
                        tx.executeWithoutResult(status -> {
                                var official = calendar.findPlayablePlayerFixture(club, fixture).orElseThrow();
                                assertEquals(home, official.homeGoals());
                                assertEquals(away, official.awayGoals());
                                assertEquals(1L, countMatchCoverage(fixture));
                                assertEquals(liveFirst ? "LIVE" : "QUICK", jdbc.queryForObject("""
                                                SELECT source FROM career_match_coverage WHERE fixture_id = ?
                                                """, String.class, fixture));
                                assertRoundPerformances(season, "PILOT_LEAGUE", match.round(), 4);
                                var scorers = playerMatchStats.findMatchScorers(fixture);
                                assertEquals(1, scorers.size());
                                var scorer = scorers.getFirst();
                                assertEquals(1L, scorer.goals());
                                assertEquals(liveFirst, scorer.playerId() == replacement);
                                assertEquals(!liveFirst, own.starterIds().contains(scorer.playerId()));
                                assertEquals(List.of(scorer.playerId()), jdbc.queryForList("""
                                                SELECT p.player_number
                                                FROM career_match_performances p JOIN career_teams t ON t.id = p.team_id
                                                WHERE p.fixture_id = ? AND t.player_controlled AND p.goals = 1
                                                """, Long.class, fixture));
                                var articles = clubNews.findLatest(club, 20);
                                assertEquals(2, articles.size());
                                assertTrue(articles.stream().anyMatch(a -> a.category() == ClubNewsRepository.Category.RECORD
                                                && a.title().equals("Premier but recensé de " + scorer.playerName())));
                                var article = articles.stream().filter(a -> a.category() == ClubNewsRepository.Category.MATCH)
                                                .findFirst().orElseThrow();
                                assertEquals(home, article.score().homeGoals());
                                assertEquals(away, article.score().awayGoals());
                                assertEquals(liveFirst, article.description().contains("but de la victoire"));
                        });
                } finally {
                        releaseFirst.countDown();
                        executor.shutdownNow();
                        executor.awaitTermination(15, TimeUnit.SECONDS);
                        ReflectionTestUtils.setField(target, "scoreSimulator", original);
                }
        }

        private CareerMatchSimulationService.MatchResult finalizeMatch(String email, long fixture, boolean live) {
                return live ? liveSessions.finish(email, fixture) : simulationService.playMatch(email, fixture);
        }

        private void awaitRelease(CountDownLatch latch) {
                try {
                        assertTrue(latch.await(15, TimeUnit.SECONDS), "Synchronisation des validations");
                } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(exception);
                }
        }

        private void assertBackendIsBlocked(int backend) throws InterruptedException {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
                while (System.nanoTime() < deadline) {
                        if (Boolean.TRUE.equals(jdbc.queryForObject(
                                        "SELECT cardinality(pg_blocking_pids(?)) > 0", Boolean.class, backend))) {
                                return;
                        }
                        Thread.sleep(25);
                }
                throw new AssertionError("La seconde validation n'a pas attendu le verrou PostgreSQL du club.");
        }

        @Test
        void countsRivalGoalsAndSavesFromTheLiveSnapshotUsingTheRosterSlot() throws Exception {
                String email = "live-rival-stats@test.fr";
                createPlayableClub(users.saveAndFlush(new User("live-rival-stats", email, "hashedPassword")),
                                "live-rival-stats");
                long season = seasonService.initializePilotSeason(email).seasonId();
                var fixture = calendar.findFirstPlayerMatch(season).orElseThrow();
                long matchId = fixture.matchId();
                String path = "/api/clubs/me/calendar/matches/" + matchId + "/live";
                mockMvc.perform(post(path).with(user(email)).with(csrf())).andExpect(status().isOk());
                var kickoff = json.readValue(jdbc.queryForObject("""
                                SELECT kickoff::text FROM career_live_match_sessions WHERE fixture_id = ?
                                """, String.class, matchId), LiveMatchSessionService.Kickoff.class);
                var opponent = fixture.playerAtHome() ? kickoff.away() : kickoff.home();
                var side = fixture.playerAtHome() ? LiveMatchEngine.Side.AWAY : LiveMatchEngine.Side.HOME;
                var scorer = opponent.squad().stream().filter(p -> p.position().equals("BU")
                                && opponent.starterIds().contains(p.id())).findFirst().orElseThrow();
                var keeper = opponent.squad().stream().filter(p -> p.position().equals("G")
                                && opponent.starterIds().contains(p.id())).findFirst().orElseThrow();
                seedFinishedMatchEvents(kickoff, matchId, List.of(
                                new LiveMatchEngine.Event(8, side, LiveMatchEngine.EventType.GOAL, scorer.id(), null),
                                new LiveMatchEngine.Event(20, side, LiveMatchEngine.EventType.SAVE, keeper.id(), null)));

                for (int i = 0; i < 2; i++) {
                        mockMvc.perform(post(path + "/finish").with(user(email)).with(csrf()))
                                        .andExpect(status().isOk())
                                        .andExpect(jsonPath(fixture.playerAtHome() ? "$.awayGoals" : "$.homeGoals").value(1));
                }
                var scored = jdbc.queryForMap("""
                                SELECT p.player_number, p.player_name, p.goals
                                FROM career_match_performances p JOIN career_teams t ON t.id = p.team_id
                                WHERE p.fixture_id = ? AND NOT t.player_controlled AND p.goals > 0
                                """, matchId);
                assertEquals((long) opponent.squad().indexOf(scorer) + 1, scored.get("player_number"));
                assertEquals(scorer.name(), scored.get("player_name"));
                assertEquals(1, scored.get("goals"));
                assertEquals(1, jdbc.queryForObject("""
                                SELECT saves FROM career_match_performances
                                WHERE fixture_id = ? AND player_number = ? AND saves > 0
                                """, Integer.class, matchId, opponent.squad().indexOf(keeper) + 1L));
                assertTrue(playerMatchStats.findMatchScorers(matchId).isEmpty());
        }

        @Test
        @WithMockUser(username = "live-kickoff@test.fr")
        void finishesTheLiveSessionAndPublishesTheScoreOnce() throws Exception {

                String email = "live-kickoff@test.fr";

                User owner = users.saveAndFlush(
                                new User("live-kickoff", email, "hashedPassword"));

                Club club = new Club(
                                owner,
                                "Malo FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                var positions = List.of(
                                "AG", "BU", "AD", "MC", "MDC", "MOC",
                                "DG", "DC", "DC", "DD", "G", "BU");

                var squad = players.saveAllAndFlush(
                                IntStream.range(0, positions.size())
                                                .mapToObj(index -> new Player(
                                                                "Joueur direct %02d".formatted(index),
                                                                positions.get(index),
                                                                (short) 80))
                                                .toList());

                club.applyPackRecruitment(Set.of(), squad);
                clubs.saveAndFlush(club);

                long seasonId = seasonService
                                .initializePilotSeason(email)
                                .seasonId();

                var fixture = calendar
                                .findFirstPlayerMatch(seasonId)
                                .orElseThrow();

                String liveUrl = "/api/clubs/me/calendar/matches/"
                                + fixture.matchId() + "/live";

                String ownSide = fixture.playerAtHome()
                                ? "$.home"
                                : "$.away";

                // 1. Vérifier la protection CSRF.
                mockMvc.perform(post(liveUrl))
                                .andExpect(status().isForbidden());

                // 2. Démarrer le match.
                String first = mockMvc.perform(
                                post(liveUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(0))
                                .andExpect(jsonPath("$.homeGoals").value(0))
                                .andExpect(jsonPath("$.awayGoals").value(0))
                                .andExpect(jsonPath(
                                                ownSide + ".starterIds.length()").value(11))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                // 3. Récupérer la minute de fin choisie.
                int endMinute = json.readTree(first)
                                .path("endMinute")
                                .asInt();

                assertTrue(
                                endMinute >= 93 && endMinute <= 99,
                                "Le match doit comporter entre 3 et 9 minutes additionnelles.");

                // 4. Vérifier qu'un deuxième démarrage
                // ne change pas la session.
                String repeated = mockMvc.perform(
                                post(liveUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                assertEquals(first, repeated);

                long sessionCount = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_live_match_sessions
                                WHERE fixture_id = ?
                                """,
                                Long.class,
                                fixture.matchId());

                assertEquals(1L, sessionCount);
                initializeLiveProgressWithSeed(
                                fixture.matchId(),
                                seedWithoutCards());
                String advanceUrl = liveUrl + "/advance";

                // 5. Avancer jusqu'à la 15e minute.
                String atFifteen = mockMvc.perform(
                                post(advanceUrl).with(csrf())
                                                .contentType("application/json")
                                                .content("{\"targetMinute\":15}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(15))
                                .andExpect(jsonPath("$.finished").value(false))
                                .andExpect(jsonPath("$.events").isArray())
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                // Répéter la demande : le résultat doit
                // rester strictement identique.
                String retried = mockMvc.perform(
                                post(advanceUrl).with(csrf())
                                                .contentType("application/json")
                                                .content("{\"targetMinute\":15}"))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                assertEquals(atFifteen, retried);

                // Impossible de revenir en arrière.
                mockMvc.perform(
                                post(advanceUrl).with(csrf())
                                                .contentType("application/json")
                                                .content("{\"targetMinute\":8}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(15));

                // 6. Effectuer un remplacement.
                String substitutionUrl = liveUrl + "/substitutions";

                String ownLineup = fixture.playerAtHome()
                                ? "$.homeLineup"
                                : "$.awayLineup";

                long outgoingId = squad.get(1).getId();
                long incomingId = squad.getLast().getId();

                String substitutionBody = """
                                {
                                    "expectedMinute": 15,
                                    "outgoingPlayerId": %d,
                                    "incomingPlayerId": %d
                                }
                                """.formatted(outgoingId, incomingId);

                String changed = mockMvc.perform(
                                post(substitutionUrl).with(csrf())
                                                .contentType("application/json")
                                                .content(substitutionBody))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(15))
                                .andExpect(jsonPath(
                                                ownLineup + ".starterIds[1]").value(incomingId))
                                .andExpect(jsonPath(
                                                ownLineup + ".benchIds").isEmpty())
                                .andExpect(jsonPath(
                                                "$.events[?(@.type == 'SUBSTITUTION')]")
                                                .isNotEmpty())
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                // Un remplacement déjà effectué
                // ne doit pas être appliqué deux fois.
                String repeatedChange = mockMvc.perform(
                                post(substitutionUrl).with(csrf())
                                                .contentType("application/json")
                                                .content(substitutionBody))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                assertEquals(changed, repeatedChange);

                // 7. Impossible de terminer à la 15e minute.
                String finishUrl = liveUrl + "/finish";

                mockMvc.perform(post(finishUrl).with(csrf()))
                                .andExpect(status().isConflict());

                // 8. Atteindre la 90e minute.
                // Le match ne doit PAS être terminé.
                mockMvc.perform(
                                post(advanceUrl).with(csrf())
                                                .contentType("application/json")
                                                .content("{\"targetMinute\":90}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(90))
                                .andExpect(jsonPath("$.finished").value(false))
                                .andExpect(jsonPath(
                                                ownLineup + ".starterIds[1]").value(incomingId));

                // Impossible de publier le résultat à 90'
                // car le temps additionnel n'est pas terminé.
                mockMvc.perform(post(finishUrl).with(csrf()))
                                .andExpect(status().isConflict());

                // 9. Avancer jusqu'à la véritable fin du match.
                String atFullTime = mockMvc.perform(
                                post(advanceUrl).with(csrf())
                                                .contentType("application/json")
                                                .content(
                                                                "{\"targetMinute\":%d}"
                                                                                .formatted(endMinute)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(endMinute))
                                .andExpect(jsonPath("$.finished").value(true))
                                .andExpect(jsonPath(
                                                ownLineup + ".starterIds[1]").value(incomingId))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                var finalProgress = json.readTree(atFullTime);

                // 10. Le match est terminé, mais les statistiques
                // ne doivent pas encore être officielles.
                Long statsBeforeFinish = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                """,
                                Long.class,
                                fixture.matchId());

                assertEquals(0L, statsBeforeFinish);
                // Aucun article ne doit être publié
                // avant la validation officielle du match.

                assertTrue(
                                clubNews.findLatest(club.getId(), 10)
                                                .isEmpty());
                // Tant que finish() n'est pas appelé,
                // le calendrier ne doit pas avancer.
                mockMvc.perform(
                                get("/api/clubs/me/calendar/next-match"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.matchId")
                                                .value(fixture.matchId()));

                // 11. Publier officiellement le résultat.
                String officialResult = mockMvc.perform(
                                post(finishUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.matchId")
                                                .value(fixture.matchId()))
                                .andExpect(jsonPath("$.homeGoals")
                                                .value(finalProgress.path("homeGoals").asInt()))
                                .andExpect(jsonPath("$.awayGoals")
                                                .value(finalProgress.path("awayGoals").asInt()))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                // 12. Sauvegarder les statistiques après
                // la première publication.
                var scorersBeforeRetry = jdbc.query("""
                                SELECT player_id, goals
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                ORDER BY player_id
                                """,
                                (row, index) -> row.getLong("player_id") + ":"
                                                + row.getInt("goals"),
                                fixture.matchId());

                // 13. Vérifier qu'une deuxième publication
                // ne modifie pas le résultat.
                String repeatedFinish = mockMvc.perform(
                                post(finishUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                assertEquals(officialResult, repeatedFinish);
                assertPublishedMatchNews(
                                email,
                                fixture.matchId(),
                                officialResult);
                var scorersAfterRetry = jdbc.query("""
                                SELECT player_id, goals
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                ORDER BY player_id
                                """,
                                (row, index) -> row.getLong("player_id") + ":"
                                                + row.getInt("goals"),
                                fixture.matchId());

                assertEquals(scorersBeforeRetry, scorersAfterRetry);

                // 14. Les buts enregistrés doivent correspondre
                // exactement au score de notre équipe.
                long expectedGoals = fixture.playerAtHome()
                                ? finalProgress.path("homeGoals").asLong()
                                : finalProgress.path("awayGoals").asLong();

                Long savedGoals = jdbc.queryForObject("""
                                SELECT COALESCE(SUM(goals), 0)
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                """,
                                Long.class,
                                fixture.matchId());

                assertEquals(expectedGoals, savedGoals);

                // 15. Aucun buteur adverse ne doit être enregistré
                // dans les statistiques de notre club.
                Long invalidPlayers = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_player_match_stats stats
                                WHERE stats.fixture_id = ?
                                  AND NOT EXISTS (
                                      SELECT 1
                                      FROM club_players cp
                                      WHERE cp.club_id = ?
                                        AND cp.player_id = stats.player_id
                                  )
                                """,
                                Long.class,
                                fixture.matchId(),
                                club.getId());

                assertEquals(0L, invalidPlayers);

                // 16. Le calendrier doit avancer
                // uniquement après la publication officielle.
                mockMvc.perform(
                                get("/api/clubs/me/calendar/next-match"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.competitionCode")
                                                .value("PILOT_LEAGUE"))
                                .andExpect(jsonPath("$.round").value(2));
        }

        @Test
        @WithMockUser(username = "calendar-play-owner@test.fr")
        void cannotPlayAnotherClubsMatch() throws Exception {
                User owner = users.saveAndFlush(new User(
                                "calendar-play-owner", "calendar-play-owner@test.fr", "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

                String otherEmail = "calendar-play-other@test.fr";
                User otherOwner = users.saveAndFlush(
                                new User("calendar-play-other", otherEmail, "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(otherOwner, "Union FC", "Union Arena", "Montpellier", "France"));

                long otherSeasonId = seasonService.initializePilotSeason(otherEmail).seasonId();
                long otherMatchId = calendar.findFirstPlayerMatch(otherSeasonId)
                                .orElseThrow().matchId();

                mockMvc.perform(post("/api/clubs/me/calendar/matches/" + otherMatchId + "/play")
                                .with(csrf()))
                                .andExpect(status().isNotFound());
        }

        @Test
        @WithMockUser(username = "calendar-play-early@test.fr")
        void refusesToPlayAFutureRound() throws Exception {
                String email = "calendar-play-early@test.fr";
                User owner = users.saveAndFlush(
                                new User("calendar-play-early", email, "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

                long seasonId = seasonService.initializePilotSeason(email).seasonId();
                long roundTwoMatchId = calendar.findPlayerMatchesInMonth(
                                seasonId, java.time.YearMonth.of(2026, 8))
                                .stream()
                                .filter(match -> match.round() == 2)
                                .findFirst()
                                .orElseThrow()
                                .matchId();

                mockMvc.perform(post("/api/clubs/me/calendar/matches/" + roundTwoMatchId + "/play")
                                .with(csrf()))
                                .andExpect(status().isConflict());
        }

        @Test
        @WithMockUser(username = "standings-empty@test.fr")
        void returnsAllEightTeamsWithZeroPointsBeforeTheFirstRound() throws Exception {
                String email = "standings-empty@test.fr";
                User owner = users.saveAndFlush(
                                new User("standings-empty", email, "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

                String endpoint = "/api/clubs/me/calendar/standings";

                mockMvc.perform(get(endpoint))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                seasonService.initializePilotSeason(email);

                mockMvc.perform(get(endpoint))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(8))
                                .andExpect(jsonPath("$[?(@.played != 0)]").isEmpty())
                                .andExpect(jsonPath("$[?(@.points != 0)]").isEmpty());
        }

        @Test
        @WithMockUser(username = "standings-results@test.fr")
        void ranksTeamsUsingOnlyPlayedMatchesAndBreaksTiesByGoalDifference() throws Exception {
                long seasonId = createSeason("standings-results");
                long competitionId = createCompetition(seasonId);
                long player = createTeam(seasonId, "Malo FC", true);
                long union = createTeam(seasonId, "Union Nord", false);
                long portSaint = createTeam(seasonId, "US Port-Saint", false);
                long valmont = createTeam(seasonId, "FC Valmont", false);

                insertFixture(seasonId, competitionId, 1, SEASON_START, player, union);
                insertFixture(seasonId, competitionId, 1, SEASON_START, portSaint, valmont);
                insertFixture(seasonId, competitionId, 2, SEASON_START.plusWeeks(1), portSaint, player);
                insertFixture(seasonId, competitionId, 2, SEASON_START.plusWeeks(1), union, valmont);
                insertFixture(seasonId, competitionId, 3, SEASON_START.plusWeeks(2), player, valmont);

                setStandingTestScore(competitionId, 1, player, 1, 3);
                setStandingTestScore(competitionId, 1, portSaint, 0, 0);
                setStandingTestScore(competitionId, 2, portSaint, 1, 3);
                setStandingTestScore(competitionId, 2, union, 0, 3);

                mockMvc.perform(get("/api/clubs/me/calendar/standings"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(4))
                                .andExpect(jsonPath("$[0].teamName").value("FC Valmont"))
                                .andExpect(jsonPath("$[0].points").value(4))
                                .andExpect(jsonPath("$[0].draws").value(1))
                                .andExpect(jsonPath("$[1].position").value(2))
                                .andExpect(jsonPath("$[1].teamName").value("Malo FC"))
                                .andExpect(jsonPath("$[1].playerControlled").value(true))
                                .andExpect(jsonPath("$[1].played").value(2))
                                .andExpect(jsonPath("$[1].wins").value(1))
                                .andExpect(jsonPath("$[1].losses").value(1))
                                .andExpect(jsonPath("$[1].goalsFor").value(4))
                                .andExpect(jsonPath("$[1].goalsAgainst").value(4))
                                .andExpect(jsonPath("$[1].goalDifference").value(0))
                                .andExpect(jsonPath("$[1].points").value(3))
                                .andExpect(jsonPath("$[2].teamName").value("Union Nord"))
                                .andExpect(jsonPath("$[2].goalDifference").value(-1))
                                .andExpect(jsonPath("$[2].points").value(3))
                                .andExpect(jsonPath("$[3].points").value(1));
        }

        private void setStandingTestScore(
                        long competitionId, int round, long homeTeamId, int homeGoals, int awayGoals) {
                int updated = jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = ?, away_goals = ?
                                WHERE competition_id = ? AND round_no = ? AND home_team_id = ?
                                """, homeGoals, awayGoals, competitionId, round, homeTeamId);

                assertEquals(1, updated);
        }

        @Test
        @WithMockUser(username = "season-lifecycle@test.fr")
        void distinguishesAnUnstartedSeasonFromAFinishedSeason() throws Exception {
                String email = "season-lifecycle@test.fr";
                User owner = users.saveAndFlush(
                                new User("season-lifecycle", email, "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

                String endpoint = "/api/clubs/me/calendar";

                mockMvc.perform(get(endpoint + "/season"))
                                .andExpect(status().isNoContent());

                long seasonId = seasonService.initializePilotSeason(email).seasonId();

                mockMvc.perform(get(endpoint + "/season"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.startsOn").value("2026-08-15"))
                                .andExpect(jsonPath("$.nextMatch.round").value(1))
                                .andExpect(jsonPath("$.completed").value(false));

                // On fixe les scores dans la base de test pour atteindre directement la fin.
                int updated = jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = 0, away_goals = 0
                                WHERE season_id = ? AND cup_slot IS NULL
                                """, seasonId);

                assertEquals(56, updated);

                long cupId = findNationalCupId(seasonId);
                cupRounds.playRound(email, cupId, 1);
                cupRounds.playRound(email, cupId, 2);
                cupRounds.playRound(email, cupId, 3);

                mockMvc.perform(get(endpoint + "/season"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.startsOn").value("2026-08-15"))
                                .andExpect(jsonPath("$.nextMatch").value(org.hamcrest.Matchers.nullValue()))
                                .andExpect(jsonPath("$.completed").value(true));

                mockMvc.perform(get(endpoint + "/next-match"))
                                .andExpect(status().isNoContent());

                mockMvc.perform(get(endpoint + "/matches").param("month", "2026-08"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(3))
                                .andExpect(jsonPath("$[0].homeGoals").value(0))
                                .andExpect(jsonPath("$[0].awayGoals").value(0));

                mockMvc.perform(get(endpoint + "/standings"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(8))
                                .andExpect(jsonPath("$[0].played").value(14))
                                .andExpect(jsonPath("$[0].points").value(14));
        }

        @Test
        void storesCupPenaltiesSeparatelyWithoutChangingLeagueStandings() {
                long seasonId = createSeason("cup-score-storage");
                long leagueId = createCompetition(seasonId);
                long player = createTeam(seasonId, "Malo FC", true);
                long opponent = createTeam(seasonId, "Union Nord", false);

                insertFixture(seasonId, leagueId, 1, SEASON_START, player, opponent);
                long leagueMatchId = calendar.findFirstPlayerMatch(seasonId).orElseThrow().matchId();
                assertEquals(1, calendar.saveFixtureScore(leagueMatchId, 2, 1));

                long cupMatchId = createCupTestFixture(seasonId, player, opponent);
                assertEquals(0, calendar.saveFixtureScore(cupMatchId, 2, 1));

                var result = new NationalCupMatchResolver.Result(
                                1, 1,
                                NationalCupMatchResolver.Side.AWAY,
                                new NationalCupMatchResolver.PenaltyScore(3, 4));

                assertEquals(1, calendar.saveNationalCupScore(cupMatchId, result));
                assertEquals(0, calendar.saveNationalCupScore(cupMatchId, result));

                var storedScores = jdbc.queryForObject("""
                                SELECT home_goals, away_goals, home_penalties, away_penalties
                                FROM career_fixtures
                                WHERE id = ?
                                """, (row, index) -> List.of(
                                row.getObject("home_goals", Integer.class),
                                row.getObject("away_goals", Integer.class),
                                row.getObject("home_penalties", Integer.class),
                                row.getObject("away_penalties", Integer.class)), cupMatchId);

                assertEquals(List.of(1, 1, 3, 4), storedScores);

                var playerStanding = calendar.findPilotLeagueStandings(seasonId).stream()
                                .filter(CareerLeagueStanding::playerControlled)
                                .findFirst()
                                .orElseThrow();

                assertEquals(1, playerStanding.played());
                assertEquals(3, playerStanding.points());
                assertEquals(2, playerStanding.goalsFor());
                assertEquals(1, playerStanding.goalsAgainst());
        }

        @Test
        void rejectsADrawnCupMatchWithoutPenalties() {
                long seasonId = createSeason("cup-missing-penalties");
                long player = createTeam(seasonId, "Malo FC", true);
                long opponent = createTeam(seasonId, "Union Nord", false);
                long cupMatchId = createCupTestFixture(seasonId, player, opponent);

                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = 1, away_goals = 1
                                WHERE id = ?
                                """, cupMatchId));
        }

        @Test
        void rejectsPenaltiesOnALeagueMatch() {
                long seasonId = createSeason("league-penalties");
                long leagueId = createCompetition(seasonId);
                long player = createTeam(seasonId, "Malo FC", true);
                long opponent = createTeam(seasonId, "Union Nord", false);

                insertFixture(seasonId, leagueId, 1, SEASON_START, player, opponent);
                long leagueMatchId = calendar.findFirstPlayerMatch(seasonId).orElseThrow().matchId();

                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = 1, away_goals = 1,
                                    home_penalties = 3, away_penalties = 4
                                WHERE id = ?
                                """, leagueMatchId));
        }

        private long createCupTestFixture(long seasonId, long homeTeamId, long awayTeamId) {
                long cupId = jdbc.queryForObject("""
                                INSERT INTO career_competitions (season_id, code, name)
                                VALUES (?, 'NATIONAL_CUP', 'Coupe nationale')
                                RETURNING id
                                """, Long.class, seasonId);

                return jdbc.queryForObject("""
                                INSERT INTO career_fixtures (
                                    season_id, competition_id, round_no, scheduled_on,
                                    home_team_id, away_team_id, cup_slot
                                )
                                VALUES (?, ?, 1, ?, ?, ?, 1)
                                RETURNING id
                                """, Long.class, seasonId, cupId, LocalDate.of(2026, 9, 9),
                                homeTeamId, awayTeamId);
        }

        @Test
        void advancesTheCupFromQuarterFinalsToFinalWithoutDuplicatingFixtures() {
                String key = "cup-round-progression";
                String email = key + "@test.fr";
                long seasonId = createSeason(key);
                long leagueId = createCompetition(seasonId);
                long cupId = calendar.insertCompetition(seasonId, "NATIONAL_CUP", "Coupe nationale");

                List<Long> teams = IntStream.range(0, 8)
                                .mapToObj(index -> createTeam(seasonId, "Équipe " + index, index == 0))
                                .toList();

                LocalDate quarterFinalDate = LocalDate.of(2026, 9, 9);
                LocalDate occupiedWednesday = quarterFinalDate.plusWeeks(4);

                insertFixture(seasonId, leagueId, 1, occupiedWednesday, teams.get(0), teams.get(1));

                for (int index = 0; index < teams.size(); index += 2) {
                        calendar.insertNationalCupFixture(
                                        seasonId, cupId, 1, index / 2 + 1, quarterFinalDate,
                                        teams.get(index), teams.get(index + 1));
                }

                cupRounds.playRound(email, cupId, 1);

                List<Long> quarterWinners = readCupRoundWinners(cupId, 1);
                var semiFinals = calendar.findNationalCupRound(seasonId, cupId, 2);

                assertEquals(4, quarterWinners.size());
                assertEquals(2, semiFinals.size());
                assertEquals(quarterWinners, List.of(
                                semiFinals.get(0).homeTeamId(), semiFinals.get(0).awayTeamId(),
                                semiFinals.get(1).homeTeamId(), semiFinals.get(1).awayTeamId()));
                assertTrue(semiFinals.stream().allMatch(
                                fixture -> fixture.scheduledOn().equals(occupiedWednesday.plusWeeks(1))));

                cupRounds.playRound(email, cupId, 1);

                assertEquals(semiFinals, calendar.findNationalCupRound(seasonId, cupId, 2));
                assertEquals(quarterWinners, readCupRoundWinners(cupId, 1));

                cupRounds.playRound(email, cupId, 2);

                List<Long> semiFinalWinners = readCupRoundWinners(cupId, 2);
                var finals = calendar.findNationalCupRound(seasonId, cupId, 3);

                assertEquals(1, finals.size());
                assertEquals(semiFinalWinners,
                                List.of(finals.getFirst().homeTeamId(), finals.getFirst().awayTeamId()));

                cupRounds.playRound(email, cupId, 3);

                assertEquals(1, readCupRoundWinners(cupId, 3).size());
                assertTrue(calendar.findNationalCupRound(seasonId, cupId, 4).isEmpty());
        }

        private List<Long> readCupRoundWinners(long competitionId, int round) {
                return jdbc.queryForList("""
                                SELECT CASE
                                    WHEN home_goals > away_goals
                                      OR (home_goals = away_goals AND home_penalties > away_penalties)
                                    THEN home_team_id
                                    ELSE away_team_id
                                END
                                FROM career_fixtures
                                WHERE competition_id = ?
                                  AND round_no = ?
                                  AND home_goals IS NOT NULL
                                ORDER BY cup_slot
                                """, Long.class, competitionId, round);
        }

        @Test
        void advancesEliminatedPlayersCupWithoutBlockingTheLeague() {
                String email = "cup-after-elimination@test.fr";
                User owner = users.saveAndFlush(
                                new User("cup-after-elimination", email, "hashedPassword"));

                createPlayableClub(owner, "cup-after-elimination");

                long seasonId = seasonService.initializePilotSeason(email).seasonId();
                long cupId = findNationalCupId(seasonId);

                // On remplace le tirage de ce test par des demies sans le club du joueur.
                jdbc.update("DELETE FROM career_fixtures WHERE competition_id = ?", cupId);
                List<Long> opponents = jdbc.queryForList("""
                                SELECT id
                                FROM career_teams
                                WHERE season_id = ? AND NOT player_controlled
                                ORDER BY id
                                LIMIT 4
                                """, Long.class, seasonId);

                LocalDate semiFinalDate = LocalDate.of(2026, 10, 21);

                calendar.insertNationalCupFixture(seasonId, cupId, 2, 1, semiFinalDate,
                                opponents.get(0), opponents.get(1));
                calendar.insertNationalCupFixture(seasonId, cupId, 2, 2, semiFinalDate,
                                opponents.get(2), opponents.get(3));

                finishLeagueRoundsThrough(seasonId, 9);

                var roundTen = calendar.findFirstPlayerMatch(seasonId).orElseThrow();
                assertEquals(10, roundTen.round());
                simulationService.playMatch(email, roundTen.matchId());

                var pendingSemiFinals = calendar.findNationalCupRound(seasonId, cupId, 2);
                assertEquals(2, pendingSemiFinals.size());
                assertTrue(pendingSemiFinals.stream().allMatch(match -> match.homeGoals() == null));

                var roundEleven = calendar.findFirstPlayerMatch(seasonId).orElseThrow();
                assertEquals(11, roundEleven.round());
                var leagueResult = simulationService.playMatch(email, roundEleven.matchId());

                assertEquals(2, readCupRoundWinners(cupId, 2).size());

                var pendingFinal = calendar.findNationalCupRound(seasonId, cupId, 3);
                assertEquals(1, pendingFinal.size());
                assertEquals(LocalDate.of(2026, 11, 18), pendingFinal.getFirst().scheduledOn());
                assertTrue(pendingFinal.getFirst().homeGoals() == null);

                assertEquals(leagueResult, simulationService.playMatch(email, roundEleven.matchId()));
                assertEquals(pendingFinal, calendar.findNationalCupRound(seasonId, cupId, 3));

                finishLeagueRoundsThrough(seasonId, 13);

                var lastLeagueMatch = calendar.findFirstPlayerMatch(seasonId).orElseThrow();
                assertEquals(14, lastLeagueMatch.round());
                simulationService.playMatch(email, lastLeagueMatch.matchId());

                assertTrue(calendar.findFirstPlayerMatch(seasonId).isEmpty());
                assertEquals(1, readCupRoundWinners(cupId, 3).size());

                var playerStanding = calendar.findPilotLeagueStandings(seasonId).stream()
                                .filter(CareerLeagueStanding::playerControlled)
                                .findFirst()
                                .orElseThrow();

                assertEquals(14, playerStanding.played());
        }

        private void finishLeagueRoundsThrough(long seasonId, int round) {
                jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = 0, away_goals = 0
                                WHERE season_id = ?
                                  AND cup_slot IS NULL
                                  AND round_no <= ?
                                  AND home_goals IS NULL
                                """, seasonId, round);
        }

        @Test
        @WithMockUser(username = "cup-player-quarter@test.fr")
        void playsThePlayersQuarterFinalBetweenTwoLeagueRounds() throws Exception {
                String email = "cup-player-quarter@test.fr";
                User owner = users.saveAndFlush(
                                new User("cup-player-quarter", email, "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France"));

                long seasonId = seasonService.initializePilotSeason(email).seasonId();
                finishLeagueRoundsThrough(seasonId, 4);
                long cupId = findNationalCupId(seasonId);
                LocalDate quarterDate = LocalDate.of(2026, 9, 9);

                String endpoint = "/api/clubs/me/calendar";
                var quarter = calendar.findFirstPlayerMatch(seasonId).orElseThrow();
                assertEquals("NATIONAL_CUP", quarter.competitionCode());
                assertEquals(quarterDate, quarter.scheduledOn());

                String playUrl = endpoint + "/matches/" + quarter.matchId() + "/play";

                String firstResult = mockMvc.perform(post(playUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.matchId").value(quarter.matchId()))
                                .andExpect(jsonPath("$.homeGoals").isNumber())
                                .andExpect(jsonPath("$.awayGoals").isNumber())
                                .andReturn().getResponse().getContentAsString();

                var semiFinals = calendar.findNationalCupRound(seasonId, cupId, 2);
                assertEquals(4, readCupRoundWinners(cupId, 1).size());
                assertEquals(2, semiFinals.size());

                String repeatedResult = mockMvc.perform(post(playUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andReturn().getResponse().getContentAsString();

                assertEquals(firstResult, repeatedResult);
                assertRoundPerformances(seasonId, "NATIONAL_CUP", 1, 3);
                assertPublishedMatchNews(
                                email,
                                quarter.matchId(),
                                firstResult);
                assertEquals(semiFinals, calendar.findNationalCupRound(seasonId, cupId, 2));

                mockMvc.perform(get(endpoint + "/next-match"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.competitionCode").value("PILOT_LEAGUE"))
                                .andExpect(jsonPath("$.round").value(5));

                var playerStanding = calendar.findPilotLeagueStandings(seasonId).stream()
                                .filter(CareerLeagueStanding::playerControlled)
                                .findFirst()
                                .orElseThrow();

                assertEquals(4, playerStanding.played());
        }

        @Test
        @WithMockUser(username = "cup-play-penalties@test.fr")
        void returnsTheStoredPenaltyScoreWhenThePlayRequestIsRepeated() throws Exception {
                long seasonId = createSeason("cup-play-penalties");
                long player = createTeam(seasonId, "Malo FC", true);
                long opponent = createTeam(seasonId, "Union Nord", false);
                long matchId = createCupTestFixture(seasonId, player, opponent);

                var stored = new NationalCupMatchResolver.Result(
                                1, 1, NationalCupMatchResolver.Side.HOME,
                                new NationalCupMatchResolver.PenaltyScore(4, 3));
                assertEquals(1, calendar.saveNationalCupScore(matchId, stored));

                mockMvc.perform(post("/api/clubs/me/calendar/matches/" + matchId + "/play")
                                .with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.homeGoals").value(1))
                                .andExpect(jsonPath("$.awayGoals").value(1))
                                .andExpect(jsonPath("$.homePenalties").value(4))
                                .andExpect(jsonPath("$.awayPenalties").value(3));
        }

        @Test
        void doesNotAddNationalCupToAnExistingSeason() {
                String key = "legacy-without-cup";
                long seasonId = createSeason(key);
                long leagueId = createCompetition(seasonId);
                long player = createTeam(seasonId, "Malo FC", true);
                long opponent = createTeam(seasonId, "Union Nord", false);
                insertFixture(seasonId, leagueId, 1, SEASON_START, player, opponent);
                var nextMatch = calendar.findFirstPlayerMatch(seasonId).orElseThrow();

                var result = seasonService.initializePilotSeason(key + "@test.fr");

                assertFalse(result.created());
                assertEquals(seasonId, result.seasonId());
                assertEquals(nextMatch, calendar.findFirstPlayerMatch(seasonId).orElseThrow());

                long competitions = jdbc.queryForObject("""
                                SELECT COUNT(*) FROM career_competitions WHERE season_id = ?
                                """, Long.class, seasonId);

                assertEquals(1L, competitions);
        }

        @Test
        void savesTheLiveLeagueScoreWithoutReplayingTheRound() {
                String email = "live-league-result@test.fr";
                User owner = users.saveAndFlush(new User("live-league-result", email, "hashedPassword"));
                createPlayableClub(owner, "live-league-result");

                long seasonId = seasonService.initializePilotSeason(email).seasonId();
                var fixture = calendar.findFirstPlayerMatch(seasonId).orElseThrow();

                int homeGoals = fixture.playerAtHome() ? 4 : 1;
                int awayGoals = fixture.playerAtHome() ? 1 : 4;

                var kickoff = liveSessions.start(email, fixture.matchId());
                seedFinishedMatchEvents(kickoff, fixture.matchId(), goalsForBothTeams(kickoff, homeGoals, awayGoals));
                var result = liveSessions.finish(email, fixture.matchId());

                assertEquals(homeGoals, result.homeGoals());
                assertEquals(awayGoals, result.awayGoals());
                assertTrue(result.homePenalties() == null && result.awayPenalties() == null);
                assertEquals(result, liveSessions.finish(email, fixture.matchId()));
                assertRoundPerformances(seasonId, "PILOT_LEAGUE", fixture.round(), 4);

                var standing = calendar.findPilotLeagueStandings(seasonId).stream()
                                .filter(CareerLeagueStanding::playerControlled)
                                .findFirst()
                                .orElseThrow();

                assertEquals(1, standing.played());
                assertEquals(3, standing.points());
                assertEquals(2, calendar.findFirstPlayerMatch(seasonId).orElseThrow().round());

                seedFinishedMatchEvents(kickoff, fixture.matchId(), List.of());
                assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                                () -> liveSessions.finish(email, fixture.matchId()));
        }

        @Test
        void savesATiedLiveCupMatchWithItsShootout() {
                String email = "live-cup-result@test.fr";
                User owner = users.saveAndFlush(new User("live-cup-result", email, "hashedPassword"));
                createPlayableClub(owner, "live-cup-result");

                long seasonId = seasonService.initializePilotSeason(email).seasonId();
                finishLeagueRoundsThrough(seasonId, 4);

                var fixture = calendar.findFirstPlayerMatch(seasonId).orElseThrow();
                assertEquals("NATIONAL_CUP", fixture.competitionCode());
                var standingsBefore = calendar.findPilotLeagueStandings(seasonId);

                var kickoff = liveSessions.start(email, fixture.matchId());
                seedFinishedMatchEvents(kickoff, fixture.matchId(), List.of());
                completeCupShootout(email, fixture.matchId());
                var result = liveSessions.finish(email, fixture.matchId());

                assertEquals(0, result.homeGoals());
                assertEquals(0, result.awayGoals());
                assertTrue(result.homePenalties() != null && result.awayPenalties() != null);
                assertFalse(result.homePenalties().equals(result.awayPenalties()));

                var semifinals = calendar.findNationalCupRound(seasonId, findNationalCupId(seasonId), 2);
                assertEquals(2, semifinals.size());

                assertEquals(result, liveSessions.finish(email, fixture.matchId()));
                assertEquals(semifinals, calendar.findNationalCupRound(seasonId, findNationalCupId(seasonId), 2));
                assertEquals(standingsBefore, calendar.findPilotLeagueStandings(seasonId));
                assertRoundPerformances(seasonId, "NATIONAL_CUP", fixture.round(), 4);
        }

        private List<LiveMatchEngine.Event> goalsForBothTeams(LiveMatchSessionService.Kickoff kickoff,
                        int homeGoals, int awayGoals) {
                return IntStream.range(0, homeGoals + awayGoals).mapToObj(index -> {
                        boolean home = index < homeGoals;
                        var team = home ? kickoff.home() : kickoff.away();
                        return new LiveMatchEngine.Event(20 + index,
                                        home ? LiveMatchEngine.Side.HOME : LiveMatchEngine.Side.AWAY,
                                        LiveMatchEngine.EventType.GOAL, team.starterIds().getFirst(), null);
                }).toList();
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void resumesLegacyQuickCupWithoutAnElevenWhenTheClubDoesNotScore() {
                assertLegacyQuickCupWithTwoKeepers(0);
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void keepsLineupValidationWhenTheLegacyClubScoresInTheQuickCup() {
                assertLegacyQuickCupWithTwoKeepers(1);
        }

        private void assertLegacyQuickCupWithTwoKeepers(int goals) {
                String key = "legacy-cup-coverage-" + goals;
                String email = key + "@test.fr";
                var owner = users.saveAndFlush(new User(key, email, "hashedPassword"));
                var club = new Club(owner, "Malo FC", "Coach Arena", "Montpellier", "France");
                var squad = players.saveAllAndFlush(IntStream.range(0, 11)
                                .mapToObj(index -> new Player(key + " " + index, index < 2 ? "G" : "DC", (short) 80))
                                .toList());
                club.applyPackRecruitment(Set.of(), squad);
                long clubId = clubs.saveAndFlush(club).getId();
                long season = seasonService.initializePilotSeason(email).seasonId();
                finishLeagueRoundsThrough(season, 4);
                var fixture = calendar.findFirstPlayerMatch(season).orElseThrow();
                assertEquals("NATIONAL_CUP", fixture.competitionCode());
                long cup = findNationalCupId(season);
                var target = AopTestUtils.getUltimateTargetObject(cupRounds);
                var original = ReflectionTestUtils.getField(target, "resolver");
                var fixed = mock(NationalCupMatchResolver.class);
                int home = fixture.playerAtHome() ? goals : 2;
                int away = fixture.playerAtHome() ? 2 : goals;
                var winner = fixture.playerAtHome() ? NationalCupMatchResolver.Side.AWAY
                                : NationalCupMatchResolver.Side.HOME;
                when(fixed.resolve(anyInt(), anyInt(), any())).thenReturn(
                                new NationalCupMatchResolver.Result(home, away, winner, null));
                ReflectionTestUtils.setField(target, "resolver", fixed);
                try {
                        if (goals > 0) {
                                assertThrows(IllegalStateException.class, () -> simulationService.playMatch(email, fixture.matchId()));
                                assertEquals(fixture, calendar.findFirstPlayerMatch(season).orElseThrow());
                                assertEquals(0L, countMatchCoverage(fixture.matchId()));
                                assertTrue(calendar.findNationalCupRound(season, cup, 2).isEmpty());
                                return;
                        }
                        var result = simulationService.playMatch(email, fixture.matchId());
                        assertEquals(home, result.homeGoals());
                        assertEquals(away, result.awayGoals());
                        assertEquals(result, simulationService.playMatch(email, fixture.matchId()));
                        assertEquals(1L, countMatchCoverage(fixture.matchId()));
                        assertEquals(false, jdbc.queryForObject("""
                                        SELECT complete FROM career_match_coverage WHERE fixture_id = ?
                                        """, Boolean.class, fixture.matchId()));
                        var performances = jdbc.queryForMap("""
                                        SELECT COUNT(*) AS players, SUM(p.goals) AS goals,
                                            COUNT(*) FILTER (WHERE t.player_controlled) AS own_players
                                        FROM career_match_performances p JOIN career_teams t ON t.id = p.team_id
                                        WHERE p.fixture_id = ?
                                        """, fixture.matchId());
                        assertEquals(11L, performances.get("players"));
                        assertEquals(2L, performances.get("goals"));
                        assertEquals(0L, performances.get("own_players"));
                        assertTrue(playerMatchStats.findMatchScorers(fixture.matchId()).isEmpty());
                        assertTrue(jdbc.queryForList("SELECT 1 FROM club_lineup_slots WHERE club_id = ?", clubId).isEmpty());
                        assertEquals(2, calendar.findNationalCupRound(season, cup, 2).size());
                        assertEquals(0L, awardCount(season));
                } finally {
                        ReflectionTestUtils.setField(target, "resolver", original);
                }
        }

        private long countMatchCoverage(long fixture) {
                return jdbc.queryForObject("SELECT COUNT(*) FROM career_match_coverage WHERE fixture_id = ?",
                                Long.class, fixture);
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void rollsBackScoresPerformancesAwardsCupAdvancementAndNewsAfterLatePublicationFailure() {
                String key = "match-publication-rollback";
                String email = key + "@test.fr";
                createPlayableClub(users.saveAndFlush(new User(key, email, "hashedPassword")), key);
                long club = clubs.findByOwner_Email(email).orElseThrow().getId();
                long season = calendar.insertSeason(club, SEASON_START);
                long own = createTeam(season, "A Coach FC", true);
                var rivals = PilotOpponentCatalog.names().stream().map(name -> createTeam(season, name, false)).toList();
                long league = createCompetition(season);
                calendar.insertFixtures(season, league, SEASON_START, List.of(
                                new LeagueScheduleGenerator.Fixture(1, own, rivals.get(0)),
                                new LeagueScheduleGenerator.Fixture(1, rivals.get(1), rivals.get(2)),
                                new LeagueScheduleGenerator.Fixture(1, rivals.get(3), rivals.get(4)),
                                new LeagueScheduleGenerator.Fixture(1, rivals.get(5), rivals.get(6))));
                long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe nationale");
                calendar.insertNationalCupFixture(season, cup, 2, 1, SEASON_START.plusDays(1), rivals.get(1), rivals.get(2));
                calendar.insertNationalCupFixture(season, cup, 2, 2, SEASON_START.plusDays(1), rivals.get(3), rivals.get(4));
                var next = calendar.findFirstPlayerMatch(season).orElseThrow();
                long fixture = next.matchId();
                var tx = new TransactionTemplate(transactions);
                var target = AopTestUtils.getUltimateTargetObject(simulationService);
                var original = ReflectionTestUtils.getField(target, "scoreSimulator");
                var fixed = mock(MatchScoreSimulator.class);
                when(fixed.simulate(anyDouble(), anyDouble(), any())).thenReturn(new MatchScoreSimulator.Score(1, 0));
                ReflectionTestUtils.setField(target, "scoreSimulator", fixed);
                try {
                        jdbc.execute("""
                                        ALTER TABLE club_news ADD CONSTRAINT test_match_publication_failure
                                        CHECK (club_id <> %d OR event_key <> 'match:%d:result')
                                        """.formatted(club, fixture));
                        try {
                                var failure = assertThrows(DataIntegrityViolationException.class,
                                                () -> simulationService.playMatch(email, fixture));
                                assertTrue(failure.getMessage().contains("test_match_publication_failure"));
                                tx.executeWithoutResult(status -> {
                                        var scores = jdbc.queryForMap("""
                                                        SELECT COUNT(*) AS fixtures, COUNT(home_goals) AS home,
                                                            COUNT(away_goals) AS away, COUNT(home_penalties) AS penalties
                                                        FROM career_fixtures WHERE season_id = ?
                                                        """, season);
                                        assertEquals(6L, scores.get("fixtures"));
                                        assertEquals(0L, scores.get("home"));
                                        assertEquals(0L, scores.get("away"));
                                        assertEquals(0L, scores.get("penalties"));
                                        for (String table : List.of("career_match_coverage",
                                                        "career_match_performances", "career_player_match_stats")) {
                                                assertEquals(0L, jdbc.queryForObject("""
                                                                SELECT COUNT(*) FROM %s written
                                                                JOIN career_fixtures f ON f.id = written.fixture_id
                                                                WHERE f.season_id = ?
                                                                """.formatted(table), Long.class, season));
                                        }
                                        assertEquals(0L, awardCount(season));
                                        assertEquals(0L, supportersCount(club));
                                        assertEconomy(club, 0, 0);
                                        assertTrue(jdbc.queryForList("""
                                                        SELECT * FROM club_supporter_events WHERE club_id = ?
                                                        """, club).isEmpty());
                                        assertTrue(calendar.findNationalCupRound(season, cup, 3).isEmpty());
                                        assertEquals(next, calendar.findFirstPlayerMatch(season).orElseThrow());
                                        assertFalse(calendar.isSeasonCompleted(season));
                                        assertTrue(clubNews.findLatest(club, 50).isEmpty());
                                });
                        } finally {
                                jdbc.execute("ALTER TABLE club_news DROP CONSTRAINT test_match_publication_failure");
                        }

                        assertEquals(1, simulationService.playMatch(email, fixture).homeGoals());
                        tx.executeWithoutResult(status -> {
                                assertRoundPerformances(season, "PILOT_LEAGUE", 1, 4);
                                assertRoundPerformances(season, "NATIONAL_CUP", 2, 2);
                                assertRoundPerformances(season, "NATIONAL_CUP", 3, 1);
                                assertEquals(2L, awardCount(season));
                                assertEquals(3150L, supportersCount(club));
                                assertEconomy(club, 1025, 2);
                                assertTrue(calendar.isSeasonCompleted(season));
                                assertEquals(1, playerMatchStats.findMatchScorers(fixture).size());
                                var articles = clubNews.findLatest(club, 50);
                                assertTrue(articles.stream().anyMatch(a -> a.category() == ClubNewsRepository.Category.AWARD));
                                assertTrue(articles.stream().anyMatch(a -> a.score() != null
                                                && a.score().homeTeam().equals("A Coach FC")));
                        });
                } finally {
                        ReflectionTestUtils.setField(target, "scoreSimulator", original);
                }
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void publishesALiveCupFinalWonOnPenaltiesWithoutCountingShootoutGoals() throws Exception {
                String key = "complete-live-cup-final";
                String email = key + "@test.fr";
                createPlayableClub(users.saveAndFlush(new User(key, email, "hashedPassword")), key);
                String otherEmail = "foreign-shootout@test.fr";
                createPlayableClub(users.saveAndFlush(new User("foreign-shootout", otherEmail, "hashedPassword")),
                                "foreign-shootout");
                long club = clubs.findByOwner_Email(email).orElseThrow().getId();
                long season = calendar.insertSeason(club, SEASON_START);
                long own = createTeam(season, "Coach FC", true);
                long rival = createTeam(season, "FC Valmont", false);
                long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe nationale");
                calendar.insertNationalCupFixture(season, cup, 3, 1, SEASON_START, own, rival);
                long fixture = calendar.findFirstPlayerMatch(season).orElseThrow().matchId();
                var kickoff = liveSessions.start(email, fixture);
                var events = goalsForBothTeams(kickoff, 1, 1);
                var finished = seedFinishedMatchEvents(kickoff, fixture, events);
                assertThrows(IllegalTransactionStateException.class,
                                () -> simulationService.saveLiveResult(email, fixture, kickoff, finished, null));
                assertEquals(0L, countMatchCoverage(fixture));
                assertEquals(fixture, calendar.findFirstPlayerMatch(season).orElseThrow().matchId());

                String path = "/api/clubs/me/calendar/matches/" + fixture;
                String command = """
                                {"expectedKickIndex":0,"direction":"CENTER"}
                                """;
                mockMvc.perform(get(path + "/live/progress").with(user(email)))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.phase").value("SHOOTOUT"))
                                .andExpect(jsonPath("$.finished").value(false))
                                .andExpect(jsonPath("$.shootout.nextKick.index").value(0))
                                .andExpect(jsonPath("$.shootout.nextKick.shot").doesNotExist())
                                .andExpect(jsonPath("$.shootout.kicks").isEmpty());
                mockMvc.perform(post(path + "/live/shootout/kicks").with(user(email))
                                .contentType(MediaType.APPLICATION_JSON).content(command)).andExpect(status().isForbidden());
                mockMvc.perform(post(path + "/live/shootout/kicks").with(user(email)).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content(command.replace("CENTER", "UNKNOWN")))
                                .andExpect(status().isBadRequest());
                mockMvc.perform(post(path + "/live/shootout/kicks").with(user(email)).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content(command.replace(":0", ":0.5")))
                                .andExpect(status().isBadRequest());
                mockMvc.perform(post(path + "/live/shootout/kicks").with(user(otherEmail)).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content(command)).andExpect(status().isNotFound());
                mockMvc.perform(post(path + "/live/advance").with(user(email)).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content("{\"targetMinute\":" + kickoff.endMinute() + "}"))
                                .andExpect(status().isOk()).andExpect(jsonPath("$.shootout.kicks").isEmpty());
                mockMvc.perform(post(path + "/play").with(user(email)).with(csrf())).andExpect(status().isConflict());
                mockMvc.perform(post(path + "/live/finish").with(user(email)).with(csrf())).andExpect(status().isConflict());

                var sessions = AopTestUtils.getUltimateTargetObject(liveSessions);
                var oldRandom = ReflectionTestUtils.getField(sessions, "shootoutRandom");
                var kicks = scriptedShootout();
                ReflectionTestUtils.setField(sessions, "shootoutRandom", kicks);
                try {
                        var ready = new CyclicBarrier(2);
                        Callable<String> duplicate = () -> {
                                ready.await(10, TimeUnit.SECONDS);
                                return mockMvc.perform(post(path + "/live/shootout/kicks").with(user(email)).with(csrf())
                                                .contentType(MediaType.APPLICATION_JSON).content(command))
                                                .andExpect(status().isOk()).andExpect(jsonPath("$.shootout.kicks.length()").value(1))
                                                .andReturn().getResponse().getContentAsString();
                        };
                        try (var executor = Executors.newFixedThreadPool(2)) {
                                var first = executor.submit(duplicate);
                                var replay = executor.submit(duplicate);
                                assertEquals(first.get(15, TimeUnit.SECONDS), replay.get(15, TimeUnit.SECONDS));
                        }
                        verify(kicks, times(1)).nextDouble();
                        mockMvc.perform(post(path + "/live/shootout/kicks").with(user(email)).with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON).content(command.replace("CENTER", "TOP_LEFT")))
                                        .andExpect(status().isConflict());
                        assertEquals(1, liveSessions.getProgress(email, fixture).shootout().kicks().size());
                        submitRemainingKicks(email, fixture, 1);
                        assertEquals(LiveMatchSessionService.Phase.READY_TO_FINISH, liveSessions.getProgress(email, fixture).phase());
                        mockMvc.perform(post(path + "/play").with(user(email)).with(csrf())).andExpect(status().isConflict());
                } finally {
                        ReflectionTestUtils.setField(sessions, "shootoutRandom", oldRandom);
                }

                var target = AopTestUtils.getUltimateTargetObject(cupRounds);
                var original = (NationalCupMatchResolver) ReflectionTestUtils.getField(target, "resolver");
                var seeded = mock(NationalCupMatchResolver.class);
                when(seeded.resolve(anyInt(), anyInt(), any())).thenAnswer(call ->
                                original.resolve(call.getArgument(0), call.getArgument(1), new Random(0)));
                ReflectionTestUtils.setField(target, "resolver", seeded);
                try {
                        var result = liveSessions.finish(email, fixture);
                        assertEquals(new CareerMatchSimulationService.MatchResult(fixture, 3, 1, 1, 4, 3), result);
                        var tx = new TransactionTemplate(transactions);
                        tx.executeWithoutResult(status -> {
                                assertEquals(own, jdbc.queryForObject("""
                                                SELECT CASE WHEN home_penalties > away_penalties THEN home_team_id ELSE away_team_id END
                                                FROM career_fixtures WHERE id = ?
                                                """, Long.class, fixture));
                                assertEquals(1L, clubHistoryService.findTrophyCounts(club).nationalCup());
                                assertRoundPerformances(season, "NATIONAL_CUP", 3, 1);
                                assertEquals("LIVE", jdbc.queryForObject("""
                                                SELECT source FROM career_match_coverage WHERE fixture_id = ? AND complete
                                                """, String.class, fixture));
                                var rivalScorer = kickoff.away().squad().stream()
                                                .filter(player -> player.id() == events.getLast().playerId()).findFirst().orElseThrow();
                                assertEquals(List.of(
                                                java.util.Map.of("team_id", own, "player_number", events.getFirst().playerId(), "goals", 1),
                                                java.util.Map.of("team_id", rival, "player_number",
                                                                kickoff.away().squad().indexOf(rivalScorer) + 1L, "goals", 1)),
                                                jdbc.queryForList("""
                                                                SELECT team_id, player_number, goals
                                                                FROM career_match_performances WHERE fixture_id = ? AND goals > 0
                                                                ORDER BY team_id
                                                                """, fixture));
                                var legacy = playerMatchStats.findMatchScorers(fixture);
                                assertEquals(1, legacy.size());
                                assertEquals(events.getFirst().playerId(), legacy.getFirst().playerId());
                                assertEquals(1L, legacy.getFirst().goals());
                        });
                        var articles = clubNews.findLatest(club, 50);
                        var article = articles.stream()
                                        .filter(a -> a.category() == ClubNewsRepository.Category.MATCH).findFirst().orElseThrow();
                        assertEquals(new ClubNewsRepository.Score("Coach FC", "FC Valmont", 1, 1), article.score());
                        assertTrue(article.description().contains("4-3"));
                        assertTrue(articles.stream().anyMatch(a -> a.category() == ClubNewsRepository.Category.TROPHY
                                        && a.title().contains("coupe nationale")));
                        var rows = jdbc.queryForList("""
                                        SELECT * FROM career_match_performances WHERE fixture_id = ? ORDER BY team_id, player_number
                                        """, fixture);
                        assertEquals(result, liveSessions.finish(email, fixture));
                        assertEquals(LiveMatchSessionService.Phase.OFFICIAL, liveSessions.getProgress(email, fixture).phase());
                        assertEquals(10, liveSessions.playKick(email, fixture, 0,
                                        InteractiveShootout.Direction.CENTER).shootout().kicks().size());
                        assertEquals(2500L, supportersCount(club));
                        assertEconomy(club, 515, 2);
                        assertEquals(List.of(
                                        java.util.Map.of("source_type", "COMPETITION_TITLE", "source_id", cup, "amount", 500L),
                                        java.util.Map.of("source_type", "MATCH_WIN", "source_id", fixture, "amount", 15L)),
                                        jdbc.queryForList("""
                                                        SELECT source_type, source_id, amount FROM club_economy_transactions
                                                        WHERE club_id = ? ORDER BY source_type
                                                        """, club));
                        assertEquals(List.of(500, 2000), jdbc.queryForList("""
                                        SELECT applied_delta FROM club_supporter_events WHERE club_id = ?
                                        ORDER BY applied_delta
                                        """, Integer.class, club));
                        assertQuickCupUsesSameSupporterRating(club, seeded);
                        assertEquals(articles, clubNews.findLatest(club, 50));
                        assertEquals(rows, jdbc.queryForList("""
                                        SELECT * FROM career_match_performances WHERE fixture_id = ? ORDER BY team_id, player_number
                                        """, fixture));
                } finally {
                        ReflectionTestUtils.setField(target, "resolver", original);
                }
        }

        private static java.util.random.RandomGenerator scriptedShootout() {
                var random = mock(java.util.random.RandomGenerator.class);
                when(random.nextDouble()).thenReturn(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, .99, .99, .99);
                return random;
        }

        private void completeCupShootout(String email, long matchId) {
                var target = AopTestUtils.getUltimateTargetObject(liveSessions);
                var original = ReflectionTestUtils.getField(target, "shootoutRandom");
                ReflectionTestUtils.setField(target, "shootoutRandom", scriptedShootout());
                try {
                        submitRemainingKicks(email, matchId, 0);
                } finally {
                        ReflectionTestUtils.setField(target, "shootoutRandom", original);
                }
        }

        private void submitRemainingKicks(String email, long matchId, int from) {
                for (int index = from; index < 10; index++) {
                        liveSessions.playKick(email, matchId, index, InteractiveShootout.Direction.CENTER);
                }
        }

        private long findNationalCupId(long seasonId) {
                return jdbc.queryForObject("""
                                SELECT id FROM career_competitions
                                WHERE season_id = ? AND code = 'NATIONAL_CUP'
                                """, Long.class, seasonId);
        }

        private long supportersCount(long club) {
                return jdbc.queryForObject("SELECT supporters_count FROM clubs WHERE id = ?", Long.class, club);
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void buysOnlyTheNextStadiumLevelAndKeepsPurchasesIsolated() throws Exception {
                var buyer = createStadiumClub("stadium-buyer", 126_000);
                var other = createStadiumClub("stadium-other", 999);
                String url = "/api/clubs/me/stadium";
                var login = user(buyer.getOwner().getEmail());
                mockMvc.perform(get(url + "/catalog")).andExpect(status().isForbidden());
                var catalog = mockMvc.perform(get(url + "/catalog").with(login)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(5));
                var capacities = List.of(1_000, 5_000, 15_000, 35_000, 70_000);
                var prices = List.of(0, 1_000, 5_000, 20_000, 100_000);
                for (int index = 0; index < prices.size(); index++) {
                        catalog.andExpect(jsonPath("$[%d].level".formatted(index)).value(index + 1))
                                .andExpect(jsonPath("$[%d].price".formatted(index)).value(prices.get(index)))
                                .andExpect(jsonPath("$[%d].capacity".formatted(index)).value(capacities.get(index)));
                }
                mockMvc.perform(get("/api/clubs/me").with(login)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.stadiumLevel").value(1));
                mockMvc.perform(get(url).with(login)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.current.level").value(1))
                        .andExpect(jsonPath("$.nextUpgrade.price").value(1_000));
                mockMvc.perform(post(url + "/upgrades").with(login)
                                .contentType("application/json").content("{\"targetLevel\":2}"))
                        .andExpect(status().isForbidden());
                requestStadiumUpgrade(buyer, "{\"targetLevel\":2.5}").andExpect(status().isBadRequest());
                requestStadiumUpgrade(buyer, "{\"targetLevel\":3}").andExpect(status().isConflict());
                requestStadiumUpgrade(other, "{\"targetLevel\":2,\"price\":0}").andExpect(status().isConflict())
                        .andExpect(jsonPath("$.detail").value("Solde de Moskitos insuffisant."));
                requestStadiumUpgrade(buyer, "{\"targetLevel\":2,\"price\":0,\"clubId\":" + other.getId() + "}")
                        .andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(125_000))
                        .andExpect(jsonPath("$.stadiumName").value("Coach Arena"));
                requestStadiumUpgrade(buyer, "{\"targetLevel\":2}").andExpect(status().isOk())
                        .andExpect(jsonPath("$.balance").value(125_000));
                for (int level = 3; level <= 5; level++) {
                        requestStadiumUpgrade(buyer, "{\"targetLevel\":" + level + "}")
                                .andExpect(status().isOk()).andExpect(jsonPath("$.current.level").value(level));
                }
                requestStadiumUpgrade(buyer, "{\"targetLevel\":5}").andExpect(status().isOk())
                        .andExpect(jsonPath("$.balance").value(0))
                        .andExpect(jsonPath("$.nextUpgrade").isEmpty());
                requestStadiumUpgrade(buyer, "{\"targetLevel\":4}").andExpect(status().isConflict());
                requestStadiumUpgrade(buyer, "{\"targetLevel\":6}").andExpect(status().isBadRequest());
                assertStadiumAccount(buyer.getId(), 5, 0, List.of(-1_000L, -5_000L, -20_000L, -100_000L));
                assertStadiumAccount(other.getId(), 1, 999, List.of());
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void rollsBackStadiumPaymentWhenTheClubUpdateFails() {
                var club = createStadiumClub("stadium-rollback", 1000);
                jdbc.execute("""
                                ALTER TABLE clubs ADD CONSTRAINT test_stadium_update_failure
                                CHECK (id <> %d OR stadium_level = 1)
                                """.formatted(club.getId()));
                try {
                        assertThrows(DataIntegrityViolationException.class,
                                () -> stadiums.buyUpgrade(club.getOwner().getEmail(), 2));
                        assertStadiumAccount(club.getId(), 1, 1000, List.of());
                } finally {
                        jdbc.execute("ALTER TABLE clubs DROP CONSTRAINT test_stadium_update_failure");
                }
                stadiums.buyUpgrade(club.getOwner().getEmail(), 2);
                assertStadiumAccount(club.getId(), 2, 0, List.of(-1000L));
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void serializesStadiumPurchasesAKitPurchaseAndASportingCredit() throws Exception {
                String key = "stadium-concurrent";
                String email = key + "@test.fr";
                createPlayableClub(users.saveAndFlush(new User(key, email, "hashedPassword")), key);
                long club = clubs.findByOwner_Email(email).orElseThrow().getId();
                jdbc.update("UPDATE clubs SET balance = 3500 WHERE id = ?", club);
                long season = seasonService.initializePilotSeason(email).seasonId();
                long match = calendar.findFirstPlayerMatch(season).orElseThrow().matchId();
                boolean atHome = calendar.findPlayablePlayerFixture(club, match).orElseThrow().playerAtHome();
                var target = AopTestUtils.getUltimateTargetObject(simulationService);
                var original = ReflectionTestUtils.getField(target, "scoreSimulator");
                var fixed = mock(MatchScoreSimulator.class);
                when(fixed.simulate(anyDouble(), anyDouble(), any())).thenReturn(
                                atHome ? new MatchScoreSimulator.Score(1, 0) : new MatchScoreSimulator.Score(0, 1));
                ReflectionTestUtils.setField(target, "scoreSimulator", fixed);
                var start = new CyclicBarrier(4);
                try (var executor = Executors.newFixedThreadPool(4)) {
                        Callable<ClubStadiumService.StadiumResponse> purchase = () -> {
                                start.await(10, TimeUnit.SECONDS);
                                return stadiums.buyUpgrade(email, 2);
                        };
                        var first = executor.submit(purchase);
                        var second = executor.submit(purchase);
                        var kit = executor.submit(() -> {
                                start.await(10, TimeUnit.SECONDS);
                                return requestKitPurchase(email, "rayures", KIT_PALETTE).andReturn().getResponse().getStatus();
                        });
                        var credit = executor.submit(() -> {
                                start.await(10, TimeUnit.SECONDS);
                                return simulationService.playMatch(email, match);
                        });
                        assertEquals(2, first.get(20, TimeUnit.SECONDS).current().level());
                        assertEquals(2, second.get(20, TimeUnit.SECONDS).current().level());
                        assertEquals(200, kit.get(20, TimeUnit.SECONDS));
                        assertEquals(match, credit.get(20, TimeUnit.SECONDS).matchId());
                        assertStadiumAccount(club, 2, 25, List.of(-1000L));
                        assertEquals(List.of(-2500L), kitDebits(club));
                        assertEquals(List.of(25L), jdbc.queryForList("""
                                        SELECT amount FROM club_economy_transactions
                                        WHERE club_id = ? AND source_type = 'MATCH_WIN' AND source_id = ?
                                        """, Long.class, club, match));
                        assertTrue(supportersCount(club) >= 150);
                } finally {
                        ReflectionTestUtils.setField(target, "scoreSimulator", original);
                }
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void buysAndActivatesOwnedKitsWithTheirOwnPalettes() throws Exception {
                var buyer = createStadiumClub("kit-buyer", 5000);
                var other = createStadiumClub("kit-other", 2499);
                String email = buyer.getOwner().getEmail();
                mockMvc.perform(get(KIT_API + "/catalog")).andExpect(status().isForbidden());
                mockMvc.perform(get(KIT_API + "/catalog").with(user(email))).andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(10))
                        .andExpect(jsonPath("$[0].id").value("classique"))
                        .andExpect(jsonPath("$[0].price").value(2500))
                        .andExpect(jsonPath("$[1].id").value("rayures"))
                        .andExpect(jsonPath("$[1].price").value(2500))
                        .andExpect(jsonPath("$[2].id").value("diagonale"))
                        .andExpect(jsonPath("$[2].price").value(2500));
                mockMvc.perform(get(KIT_API).with(user(email))).andExpect(status().isOk())
                        .andExpect(jsonPath("$.activeModelId").value("classique"))
                        .andExpect(jsonPath("$.owned.length()").value(1))
                        .andExpect(jsonPath("$.owned[0].palette.primaryColor").value("#006341"));
                requestKitPurchase(email, "inconnu", KIT_PALETTE).andExpect(status().isNotFound());
                requestKitPurchase(email, "rayures", "{\"primaryColor\":\"red\"}")
                        .andExpect(status().isBadRequest());
                requestKitPurchase(other.getOwner().getEmail(), "rayures", KIT_PALETTE)
                        .andExpect(status().isConflict());
                activateKit(email, "rayures").andExpect(status().isConflict());

                requestKitPurchase(email, "rayures", KIT_PALETTE).andExpect(status().isOk())
                        .andExpect(jsonPath("$.balance").value(2500))
                        .andExpect(jsonPath("$.activeModelId").value("classique"));
                requestKitPurchase(email, "rayures", KIT_PALETTE.replace("#abcdef", "#000000"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.owned[1].palette.primaryColor").value("#ABCDEF"));
                requestKitPurchase(email, "diagonale", KIT_PALETTE).andExpect(status().isOk())
                        .andExpect(jsonPath("$.balance").value(0));
                activateKit(email, "rayures").andExpect(status().isOk())
                        .andExpect(jsonPath("$.activeModelId").value("rayures"))
                        .andExpect(jsonPath("$.balance").value(0));
                mockMvc.perform(get("/api/clubs/me").with(user(email))).andExpect(status().isOk())
                        .andExpect(jsonPath("$.homeKitId").value("rayures"))
                        .andExpect(jsonPath("$.primaryColor").value("#ABCDEF"))
                        .andExpect(jsonPath("$.secondaryColor").value("#123456"))
                        .andExpect(jsonPath("$.detailColor").value("#AABBCC"));
                activateKit(email, "classique").andExpect(status().isOk());
                mockMvc.perform(get("/api/clubs/me").with(user(email))).andExpect(status().isOk())
                        .andExpect(jsonPath("$.homeKitId").value("classique"))
                        .andExpect(jsonPath("$.primaryColor").value("#006341"));
                activateKit(other.getOwner().getEmail(), "rayures").andExpect(status().isConflict());
                assertEquals(List.of(-2500L, -2500L), kitDebits(buyer.getId()));
                assertEquals(0L, clubs.findById(buyer.getId()).orElseThrow().getBalance());
                assertTrue(kitDebits(other.getId()).isEmpty());
                assertEquals(2499L, clubs.findById(other.getId()).orElseThrow().getBalance());
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void chargesForClassiqueWhenItIsNotOwnedAndForNewModels() throws Exception {
                var owner = users.saveAndFlush(new User("kit-custom", "kit-custom@test.fr", "hashedPassword"));
                var club = new Club(owner, "Coach FC", "Coach Arena", "Montpellier", "France");
                club.customize("Supporters", "lion", "rayures", "#008844", "#FFFFFF", "#002211");
                club.applyBalanceChange(10_000);
                clubs.saveAndFlush(club);
                String email = owner.getEmail();

                requestKitPurchase(email, "rayures", KIT_PALETTE).andExpect(status().isOk())
                        .andExpect(jsonPath("$.balance").value(10000));
                requestKitPurchase(email, "classique", KIT_PALETTE).andExpect(status().isOk())
                        .andExpect(jsonPath("$.balance").value(7500));
                requestKitPurchase(email, "damier", KIT_PALETTE).andExpect(status().isOk())
                        .andExpect(jsonPath("$.balance").value(0))
                        .andExpect(jsonPath("$.activeModelId").value("rayures"));
                activateKit(email, "damier").andExpect(status().isOk())
                        .andExpect(jsonPath("$.activeModelId").value("damier"));

                assertEquals(List.of("classique", "damier", "rayures"), kitModels(club.getId()));
                assertEquals(List.of(-2500L, -7500L), kitDebits(club.getId()));
                assertEquals(List.of(1L, 10L), jdbc.queryForList("""
                        SELECT source_id FROM club_economy_transactions
                        WHERE club_id = ? AND source_type = 'KIT_PURCHASE' ORDER BY source_id
                        """, Long.class, club.getId()));
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void rollsBackKitDebitWhenThePossessionInsertFails() throws Exception {
                var club = createStadiumClub("kit-rollback", 2500);
                jdbc.execute("""
                        ALTER TABLE club_kits ADD CONSTRAINT test_kit_write_failure
                        CHECK (club_id <> %d OR model_id <> 'rayures')
                        """.formatted(club.getId()));
                try {
                        assertThrows(jakarta.servlet.ServletException.class,
                                () -> requestKitPurchase(club.getOwner().getEmail(), "rayures", KIT_PALETTE));
                        assertEquals(2500L, clubs.findById(club.getId()).orElseThrow().getBalance());
                        assertTrue(kitDebits(club.getId()).isEmpty());
                        assertEquals(List.of("classique"), kitModels(club.getId()));
                } finally {
                        jdbc.execute("ALTER TABLE club_kits DROP CONSTRAINT test_kit_write_failure");
                }
                requestKitPurchase(club.getOwner().getEmail(), "rayures", KIT_PALETTE).andExpect(status().isOk());
                assertEquals(List.of(-2500L), kitDebits(club.getId()));
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void serializesDuplicateKitPurchasesAndPreventsOverspendingWithStadiumPurchases() throws Exception {
                var duplicate = createStadiumClub("kit-duplicate", 2500);
                String email = duplicate.getOwner().getEmail();
                var duplicateResults = racePurchases(
                        () -> requestKitPurchase(email, "rayures", KIT_PALETTE).andReturn().getResponse().getStatus(),
                        () -> requestKitPurchase(email, "rayures", KIT_PALETTE).andReturn().getResponse().getStatus());
                assertEquals(List.of(200, 200), duplicateResults);
                assertEquals(List.of("classique", "rayures"), kitModels(duplicate.getId()));
                assertEquals(List.of(-2500L), kitDebits(duplicate.getId()));
                assertEquals(0L, clubs.findById(duplicate.getId()).orElseThrow().getBalance());

                var budget = createStadiumClub("kit-shared-budget", 2500);
                var results = racePurchases(
                        () -> requestKitPurchase(budget.getOwner().getEmail(), "rayures", KIT_PALETTE).andReturn().getResponse().getStatus(),
                        () -> requestStadiumUpgrade(budget, "{\"targetLevel\":2}").andReturn().getResponse().getStatus());
                assertEquals(List.of(200, 409), results.stream().sorted().toList());
                if (results.getFirst() == 200) {
                        assertStadiumAccount(budget.getId(), 1, 0, List.of());
                        assertEquals(List.of("classique", "rayures"), kitModels(budget.getId()));
                        assertEquals(List.of(-2500L), kitDebits(budget.getId()));
                } else {
                        assertStadiumAccount(budget.getId(), 2, 1500, List.of(-1000L));
                        assertEquals(List.of("classique"), kitModels(budget.getId()));
                        assertTrue(kitDebits(budget.getId()).isEmpty());
                }
        }

        private List<Integer> racePurchases(Callable<Integer> first, Callable<Integer> second) throws Exception {
                var start = new CyclicBarrier(2);
                try (var executor = Executors.newFixedThreadPool(2)) {
                        var one = executor.submit(() -> { start.await(10, TimeUnit.SECONDS); return first.call(); });
                        var two = executor.submit(() -> { start.await(10, TimeUnit.SECONDS); return second.call(); });
                        return List.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS));
                }
        }

        private org.springframework.test.web.servlet.ResultActions requestKitPurchase(String email, String model, String palette)
                        throws Exception {
                return mockMvc.perform(post(KIT_API + "/purchases").with(user(email)).with(csrf())
                        .contentType("application/json").content("{\"modelId\":\"" + model + "\",\"palette\":" + palette + "}"));
        }

        private org.springframework.test.web.servlet.ResultActions activateKit(String email, String model) throws Exception {
                return mockMvc.perform(put(KIT_API + "/active").with(user(email)).with(csrf())
                        .contentType("application/json").content("{\"modelId\":\"" + model + "\"}"));
        }

        private List<String> kitModels(long club) {
                return jdbc.queryForList("SELECT model_id FROM club_kits WHERE club_id = ? ORDER BY model_id", String.class, club);
        }

        private List<Long> kitDebits(long club) {
                return jdbc.queryForList("""
                        SELECT amount FROM club_economy_transactions
                        WHERE club_id = ? AND source_type = 'KIT_PURCHASE' ORDER BY source_id
                        """, Long.class, club);
        }

        private Club createStadiumClub(String key, long balance) {
                var owner = users.saveAndFlush(new User(key, key + "@test.fr", "hashedPassword"));
                var club = new Club(owner, "Coach FC", "Coach Arena", "Montpellier", "France");
                club.applyBalanceChange(balance);
                return clubs.saveAndFlush(club);
        }

        private org.springframework.test.web.servlet.ResultActions requestStadiumUpgrade(Club club, String body) throws Exception {
                return mockMvc.perform(post("/api/clubs/me/stadium/upgrades").with(user(club.getOwner().getEmail()))
                                .with(csrf()).contentType("application/json").content(body));
        }

        private void assertStadiumAccount(long club, int level, long balance, List<Long> debits) {
                assertEquals(level, jdbc.queryForObject("SELECT stadium_level FROM clubs WHERE id = ?", Integer.class, club));
                assertEquals(balance, jdbc.queryForObject("SELECT balance FROM clubs WHERE id = ?", Long.class, club));
                assertEquals(debits, jdbc.queryForList("""
                                SELECT amount FROM club_economy_transactions
                                WHERE club_id = ? AND source_type = 'STADIUM_UPGRADE' ORDER BY source_id
                                """, Long.class, club));
        }

        private void assertEconomy(long club, long expectedBalance, long expectedTransactions) {
                assertEquals(expectedBalance, jdbc.queryForObject(
                                "SELECT balance FROM clubs WHERE id = ?", Long.class, club));
                var totals = jdbc.queryForMap("""
                                SELECT COUNT(*) AS entries, COALESCE(SUM(amount), 0)::bigint AS total
                                FROM club_economy_transactions WHERE club_id = ?
                                """, club);
                assertEquals(expectedTransactions, totals.get("entries"));
                assertEquals(expectedBalance, totals.get("total"));
        }

        @Test
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        void appliesLeagueSupporterChangesAndAwardsTitleWhileCupIsPending() {
                String key = "league-supporter-progression";
                String email = key + "@test.fr";
                createPlayableClub(users.saveAndFlush(new User(key, email, "hashedPassword")), key);
                long club = clubs.findByOwner_Email(email).orElseThrow().getId();
                long season = calendar.insertSeason(club, SEASON_START);
                long own = createTeam(season, "Coach FC", true);
                var rivals = PilotOpponentCatalog.names().stream().map(name -> createTeam(season, name, false)).toList();
                long league = createCompetition(season);
                var opponentOrder = List.of(0, 2, 1, 3, 4);
                for (int index = 0; index < opponentOrder.size(); index++) {
                        long opponent = rivals.get(opponentOrder.get(index));
                        var others = rivals.stream().filter(team -> team != opponent).toList();
                        int round = index + 1;
                        calendar.insertFixtures(season, league, SEASON_START, List.of(
                                        new LeagueScheduleGenerator.Fixture(round, own, opponent),
                                        new LeagueScheduleGenerator.Fixture(round, others.get(0), others.get(1)),
                                        new LeagueScheduleGenerator.Fixture(round, others.get(2), others.get(3)),
                                        new LeagueScheduleGenerator.Fixture(round, others.get(4), others.get(5))));
                }
                long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe nationale");
                calendar.insertNationalCupFixture(season, cup, 3, 1, SEASON_START.plusWeeks(6), own, rivals.getFirst());

                var target = AopTestUtils.getUltimateTargetObject(simulationService);
                var original = ReflectionTestUtils.getField(target, "scoreSimulator");
                var fixed = mock(MatchScoreSimulator.class);
                var draw = new MatchScoreSimulator.Score(0, 0);
                var loss = new MatchScoreSimulator.Score(0, 1);
                var win = new MatchScoreSimulator.Score(3, 0);
                when(fixed.simulate(anyDouble(), anyDouble(), any())).thenReturn(
                                loss, draw, draw, draw,
                                win, draw, draw, draw,
                                loss, draw, draw, draw,
                                draw, draw, draw, draw,
                                win, draw, draw, draw);
                ReflectionTestUtils.setField(target, "scoreSimulator", fixed);
                try {
                        var supporterTotals = List.of(0L, 150L, 100L, 100L, 3550L);
                        var balances = List.of(0L, 25L, 25L, 25L, 1050L);
                        var transactions = List.of(0L, 1L, 1L, 1L, 3L);
                        for (int round = 0; round < supporterTotals.size(); round++) {
                                long fixture = calendar.findFirstPlayerMatch(season).orElseThrow().matchId();
                                simulationService.playMatch(email, fixture);
                                assertEquals(supporterTotals.get(round), supportersCount(club));
                                assertEconomy(club, balances.get(round), transactions.get(round));
                        }
                        assertFalse(calendar.isSeasonCompleted(season));
                        assertEquals(0L, clubHistoryService.findTrophyCounts(club).league());
                        assertEquals(List.of(-50, 150, -50, 0, 450), jdbc.queryForList("""
                                        SELECT requested_delta FROM club_supporter_events
                                        WHERE club_id = ? AND fixture_id IS NOT NULL ORDER BY fixture_id
                                        """, Integer.class, club));
                        assertEquals(List.of(0, 150, -50, 0, 450), jdbc.queryForList("""
                                        SELECT applied_delta FROM club_supporter_events
                                        WHERE club_id = ? AND fixture_id IS NOT NULL ORDER BY fixture_id
                                        """, Integer.class, club));
                } finally {
                        ReflectionTestUtils.setField(target, "scoreSimulator", original);
                }
        }

        private void assertQuickCupUsesSameSupporterRating(long liveClub, NationalCupMatchResolver resolver) {
                String key = "complete-quick-cup-final";
                String email = key + "@test.fr";
                createPlayableClub(users.saveAndFlush(new User(key, email, "hashedPassword")), key);
                long club = clubs.findByOwner_Email(email).orElseThrow().getId();
                long season = calendar.insertSeason(club, SEASON_START);
                long own = createTeam(season, "Coach FC", true);
                long rival = createTeam(season, "FC Valmont", false);
                long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe nationale");
                calendar.insertNationalCupFixture(season, cup, 3, 1, SEASON_START, rival, own);
                long fixture = calendar.findFirstPlayerMatch(season).orElseThrow().matchId();
                when(resolver.resolve(anyInt(), anyInt(), any())).thenReturn(new NationalCupMatchResolver.Result(
                                1, 1, NationalCupMatchResolver.Side.AWAY, new NationalCupMatchResolver.PenaltyScore(3, 4)));
                assertEquals(0L, supportersCount(club));
                assertEconomy(club, 0, 0);
                simulationService.playMatch(email, fixture);
                assertEquals(2500L, supportersCount(club));
                assertEquals(2500L, supportersCount(liveClub));
                assertEconomy(club, 515, 2);
                assertEconomy(liveClub, 515, 2);
        }

        private void createPlayableClub(User owner, String key) {

                var positions = List.of(
                                "AG", "BU", "AD",
                                "MC", "MDC", "MOC",
                                "DG", "DC", "DC", "DD",
                                "G");

                // Deux joueurs par emplacement : 22 joueurs au total.
                var squad = players.saveAllAndFlush(
                                IntStream.range(0, 22)
                                                .mapToObj(index -> new Player(
                                                                key + " Joueur " + index,
                                                                positions.get(index % positions.size()),
                                                                (short) 80))
                                                .toList());

                Club club = new Club(
                                owner,
                                "Malo FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                club.applyPackRecruitment(Set.of(), squad);

                clubs.saveAndFlush(club);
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

        @Test
        @WithMockUser(username = "competition-scorers@test.fr")
        void aggregatesOfficialCompetitionScorersWithCoverageAndCareerIsolation() throws Exception {
                long season = createSeason("competition-scorers");
                var club = clubs.findByOwner_Email("competition-scorers@test.fr").orElseThrow().getId();
                setWolfBadge(club);
                long league = createCompetition(season);
                long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe");
                long champions = calendar.insertCompetition(season, "CHAMPIONS_LEAGUE", "C1");
                long extraLeague = jdbc.queryForObject("""
                                INSERT INTO leagues (name, country, division_level)
                                VALUES ('Championnat de test', 'Angleterre', 1) RETURNING id
                                """, Long.class);
                jdbc.update("""
                                INSERT INTO career_competitions (season_id, code, name, extra_league_id)
                                VALUES (?, 'EUROPA_LEAGUE', 'C3', ?)
                                """, season, extraLeague);
                long own = createTeam(season, "Coach FC", true);
                long rival = createTeam(season, "Union Nord", false);
                long player = players.saveAndFlush(new Player("Même nom", "BU", (short) 80)).getId();
                long secondPlayer = players.saveAndFlush(new Player("Même nom", "BU", (short) 80)).getId();
                long first = scorerFixture(season, league, 1, own, rival, 4, 1, true);
                scorerPerformance(first, own, player, 90, 2);
                scorerPerformance(first, own, secondPlayer, 90, 2);
                scorerPerformance(first, rival, player, 90, 1);
                scorerPerformance(first, own, secondPlayer + 10_000, 90, 0);
                long second = scorerFixture(season, league, 2, own, rival, 1, 0, false);
                scorerPerformance(second, own, player, 0, 1);
                scorerFixture(season, league, 3, own, rival, 0, 0, null);
                long future = scorerFixture(season, league, 4, own, rival, null, null, true);
                scorerPerformance(future, own, player, 90, 9);
                scorerFixture(season, cup, 1, own, rival, 0, 0, true);

                long finalMatch = scorerFixture(season, champions, 13, own, rival, 2, 2, true);
                jdbc.update("""
                                UPDATE career_fixtures SET bracket_slot = 1, home_extra_goals = 1,
                                    away_extra_goals = 1, home_penalties = 5, away_penalties = 4 WHERE id = ?
                                """, finalMatch);
                scorerPerformance(finalMatch, own, player, 120, 2);
                scorerPerformance(finalMatch, rival, player, 120, 2);

                long otherSeason = createSeason("competition-other");
                long otherLeague = createCompetition(otherSeason);
                long otherOwn = createTeam(otherSeason, "Autre club", true);
                long otherRival = createTeam(otherSeason, "Adversaire", false);
                long otherMatch = scorerFixture(otherSeason, otherLeague, 1, otherOwn, otherRival, 8, 0, true);
                scorerPerformance(otherMatch, otherOwn, player, 90, 8);

                String base = "/api/clubs/me/calendar";
                mockMvc.perform(get(base + "/season/competitions/PILOT_LEAGUE/scorers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.seasonId").value(season))
                                .andExpect(jsonPath("$.playedMatches").value(3))
                                .andExpect(jsonPath("$.fullyCoveredMatches").value(1))
                                .andExpect(jsonPath("$.complete").value(false))
                                .andExpect(jsonPath("$.scorers.length()").value(3))
                                .andExpect(jsonPath("$.scorers[0].customClubLogoId").value("wolf"))
                                .andExpect(jsonPath("$.scorers[0].customClubLogoPalette.primaryColor").value("#123456"))
                                .andExpect(jsonPath("$.scorers[0].customClubLogoPalette.secondaryColor").value("#ABCDEF"))
                                .andExpect(jsonPath("$.scorers[0].customClubLogoPalette.detailColor").value("#C99745"))
                                .andExpect(jsonPath("$.scorers[2].customClubLogoPalette").doesNotExist())
                                .andExpect(jsonPath("$.scorers[0].catalogPlayerId").value(player))
                                .andExpect(jsonPath("$.scorers[0].goals").value(3))
                                .andExpect(jsonPath("$.scorers[0].appearances").value(1))
                                .andExpect(jsonPath("$.scorers[1].playerNumber").value(secondPlayer))
                                .andExpect(jsonPath("$.scorers[2].playerNumber").value(player))
                                .andExpect(jsonPath("$.scorers[2].teamId").value(rival));
                mockMvc.perform(get(base + "/season/competitions/CHAMPIONS_LEAGUE/scorers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.playedMatches").value(1))
                                .andExpect(jsonPath("$.complete").value(true))
                                .andExpect(jsonPath("$.scorers[0].goals").value(2))
                                .andExpect(jsonPath("$.scorers[1].position").value(1));
                mockMvc.perform(get(base + "/season/competitions/NATIONAL_CUP/scorers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.playedMatches").value(1))
                                .andExpect(jsonPath("$.complete").value(true))
                                .andExpect(jsonPath("$.scorers").isEmpty());
                mockMvc.perform(get(base + "/season/competitions/EUROPA_LEAGUE/scorers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.playedMatches").value(0))
                                .andExpect(jsonPath("$.scorers").isEmpty());
                mockMvc.perform(get(base + "/season/competitions/OTHER/scorers"))
                                .andExpect(status().isBadRequest());
                mockMvc.perform(get(base + "/seasons/{season}/competitions/PILOT_LEAGUE/scorers", otherSeason))
                                .andExpect(status().isNotFound());

                long laterSeason = calendar.insertSeason(club, SEASON_START.plusYears(1));
                createCompetition(laterSeason);
                mockMvc.perform(get(base + "/season/competitions/PILOT_LEAGUE/scorers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.seasonId").value(laterSeason))
                                .andExpect(jsonPath("$.scorers").isEmpty());
                mockMvc.perform(get(base + "/seasons/{season}/competitions/CHAMPIONS_LEAGUE/scorers", laterSeason))
                                .andExpect(status().isNotFound());
                mockMvc.perform(get(base + "/seasons/{season}/competitions/CHAMPIONS_LEAGUE/scorers", season))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.scorers[0].goals").value(2));
        }

        @Test
        void capturesBadgePaletteOnlyForThePlayerTeamAndReadsOldCards() {
                long season = createSeason("podium-badge");
                long club = clubs.findByOwner_Email("podium-badge@test.fr").orElseThrow().getId();
                setWolfBadge(club);
                long own = createTeam(season, "Coach FC", true);
                long rival = createTeam(season, "Union Nord", false);
                var score = new InternationalBallonOr.Components(32, 12, 8, 3);
                var winner = new InternationalBallonOr.Entry(own, 21, "Coach FC", "Buteur", "BU",
                        20, 1800, 20, 0, 0, 0, null, List.of(), score, List.of());
                var runnerUp = new InternationalBallonOr.Entry(rival, 22, "Union Nord", "Adversaire", "BU",
                        20, 1800, 15, 0, 0, 0, null, List.of(), score, List.of());
                var captured = podiums.capture(season, List.of(
                        new InternationalBallonOr.Ranked(1, winner),
                        new InternationalBallonOr.Ranked(2, runnerUp)));
                var badge = captured.podium().getFirst().card();
                assertEquals("wolf", badge.customClubLogoId());
                assertEquals(new com.malo.coach.club.LogoPalette("#123456", "#ABCDEF", "#C99745"),
                        badge.customClubLogoPalette());
                assertNull(captured.podium().getLast().card().customClubLogoPalette());

                var previous = json.readValue("""
                        {"customClubLogoId":"lion","overallRating":78,"cardTier":"TITULAIRE"}
                        """, BallonOrSnapshotRepository.Card.class);
                assertEquals("lion", previous.customClubLogoId());
                assertNull(previous.customClubLogoPalette());
                assertFalse(json.valueToTree(previous).has("customClubLogoPalette"));
        }

        private void setWolfBadge(long club) {
                jdbc.update("""
                        UPDATE clubs SET logo_id = 'wolf', logo_primary_color = '#123456',
                            logo_secondary_color = '#ABCDEF', logo_detail_color = '#C99745' WHERE id = ?
                        """, club);
        }

        @Test
        @WithMockUser(username = "competition-limit@test.fr")
        void returnsSportingRanksIncludingAllTiesAtTheCutoff() throws Exception {
                long season = createSeason("competition-limit");
                long league = createCompetition(season);
                long own = createTeam(season, "Coach FC", true);
                long rival = createTeam(season, "Union Nord", false);
                for (int number = 1; number <= 23; number++) {
                        int goals = number == 1 ? 4 : number <= 18 ? 3 : number <= 22 ? 2 : 1;
                        long fixture = scorerFixture(season, league, number, rival, own, goals, 0, true);
                        scorerPerformance(fixture, rival, number, 90, goals);
                }
                mockMvc.perform(get("/api/clubs/me/calendar/season/competitions/PILOT_LEAGUE/scorers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.scorers.length()").value(22))
                                .andExpect(jsonPath("$.scorers[0].position").value(1))
                                .andExpect(jsonPath("$.scorers[1].position").value(2))
                                .andExpect(jsonPath("$.scorers[17].position").value(2))
                                .andExpect(jsonPath("$.scorers[18].position").value(19))
                                .andExpect(jsonPath("$.scorers[18].playerNumber").value(19))
                                .andExpect(jsonPath("$.scorers[21].position").value(19))
                                .andExpect(jsonPath("$.scorers[21].playerNumber").value(22));
        }

        private long scorerFixture(long season, long competition, int round, long home, long away,
                                   Integer homeGoals, Integer awayGoals, Boolean complete) {
                long id = jdbc.queryForObject("""
                                INSERT INTO career_fixtures
                                    (season_id, competition_id, round_no, scheduled_on, home_team_id, away_team_id,
                                     home_goals, away_goals)
                                VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                                """, Long.class, season, competition, round, SEASON_START.plusDays(round),
                                home, away, homeGoals, awayGoals);
                if (complete != null) {
                        jdbc.update("INSERT INTO career_match_coverage VALUES (?, 'QUICK', ?)", id, complete);
                }
                return id;
        }

        private void scorerPerformance(long fixture, long team, long number, int minutes, int goals) {
                jdbc.update("""
                                INSERT INTO career_match_performances
                                    (fixture_id, team_id, player_number, player_name, position, minutes, goals)
                                VALUES (?, ?, ?, 'Même nom', 'BU', ?, ?)
                                """, fixture, team, number, minutes, goals);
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

        @Test
        void retrievesTheLatestCareerSeasonWithoutDeletingHistory() {

                String email = "career-latest@test.fr";

                User owner = users.saveAndFlush(
                                new User("career-latest", email, "hashedPassword"));

                Club club = clubs.saveAndFlush(
                                new Club(owner, "Coach FC", "Coach Arena",
                                                "Montpellier", "France"));

                var first = seasonService.initializePilotSeason(email);

                LocalDate secondStart = LocalDate.of(2027, 8, 15);

                long secondId = calendar.insertSeason(
                                club.getId(), secondStart);

                var overview = seasonService.findPilotSeason(email)
                                .orElseThrow();

                assertEquals(secondStart, overview.startsOn());
                assertTrue(seasonService.findNextMatch(email).isEmpty());

                // L'ancienne saison reste enregistrée.
                assertEquals(
                                first.seasonId(),
                                calendar.findSeasonId(
                                                club.getId(),
                                                LocalDate.of(2026, 8, 15))
                                                .orElseThrow());

                assertEquals(
                                secondId,
                                calendar.findLatestSeason(club.getId())
                                                .orElseThrow().id());
        }

        @Test
        @WithMockUser(username = "next-season@test.fr")
        void startsNextSeasonOnlyAfterLeagueAndCupAreFinished()
                        throws Exception {

                String email = "next-season@test.fr";

                User owner = users.saveAndFlush(
                                new User("next-season", email, "hashedPassword"));

                Club club = clubs.saveAndFlush(
                                new Club(owner, "Coach FC",
                                                "Coach Arena", "Montpellier", "France"));

                long firstSeasonId = seasonService.initializePilotSeason(email).seasonId();

                String endpoint = "/api/clubs/me/calendar/season/next";

                // Impossible de passer à la suite avec des matchs à jouer.
                mockMvc.perform(post(endpoint).with(csrf()))
                                .andExpect(status().isConflict());

                // Terminer toutes les journées de championnat.
                finishLeagueRoundsThrough(firstSeasonId, 14);

                // La coupe n'est pas terminée : toujours impossible.
                mockMvc.perform(post(endpoint).with(csrf()))
                                .andExpect(status().isConflict());

                // Jouer les trois tours de la coupe.
                long cupId = findNationalCupId(firstSeasonId);

                cupRounds.playRound(email, cupId, 1);
                cupRounds.playRound(email, cupId, 2);
                cupRounds.playRound(email, cupId, 3);

                // La saison 2027/28 peut maintenant être créée.
                mockMvc.perform(post(endpoint).with(csrf()))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.created").value(true));

                var latest = calendar.findLatestSeason(club.getId())
                                .orElseThrow();

                long secondSeasonId = latest.id();

                assertNotEquals(firstSeasonId, secondSeasonId);
                assertEquals(
                                LocalDate.of(2027, 8, 15),
                                latest.startsOn());

                // Le nouveau calendrier comporte 56 matchs de
                // championnat et 4 quarts de finale de coupe.
                Long fixtureCount = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_fixtures
                                WHERE season_id = ?
                                """,
                                Long.class,
                                secondSeasonId);

                assertEquals(60L, fixtureCount);

                // Le nouveau championnat commence avec zéro match joué.
                var newStandings = calendar.findPilotLeagueStandings(secondSeasonId);

                assertEquals(8, newStandings.size());

                assertTrue(newStandings.stream()
                                .allMatch(row -> row.played() == 0));

                // L'ancien classement doit rester intact.
                var oldStandings = calendar.findPilotLeagueStandings(firstSeasonId);

                assertTrue(oldStandings.stream()
                                .allMatch(row -> row.played() == 14));

                // Le prochain match doit appartenir à la nouvelle saison.
                var nextMatch = seasonService.findNextMatch(email)
                                .orElseThrow();

                assertEquals(1, nextMatch.round());
                assertEquals(
                                LocalDate.of(2027, 8, 21),
                                nextMatch.scheduledOn());

                // Un deuxième appel ne crée pas une troisième saison.
                mockMvc.perform(post(endpoint).with(csrf()))
                                .andExpect(status().isConflict());

                assertEquals(
                                secondSeasonId,
                                calendar.findLatestSeason(club.getId())
                                                .orElseThrow()
                                                .id());
        }

        @Test
        @WithMockUser(username = "no-first-season@test.fr")
        void refusesNextSeasonWhenCareerHasNotStarted()
                        throws Exception {

                User owner = users.saveAndFlush(
                                new User(
                                                "no-first-season",
                                                "no-first-season@test.fr",
                                                "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(
                                                owner,
                                                "Coach FC",
                                                "Coach Arena",
                                                "Montpellier",
                                                "France"));

                mockMvc.perform(
                                post("/api/clubs/me/calendar/season/next")
                                                .with(csrf()))
                                .andExpect(status().isConflict());
        }

        @Test
        @WithMockUser(username = "season-report@test.fr")
        void exposesSeasonReportAndPreservesItAfterNextSeason()
                        throws Exception {

                String email = "season-report@test.fr";

                User owner = users.saveAndFlush(
                                new User(
                                                "season-report",
                                                email,
                                                "hashedPassword"));

                Club club = clubs.saveAndFlush(
                                new Club(
                                                owner,
                                                "Coach FC",
                                                "Coach Arena",
                                                "Montpellier",
                                                "France"));

                long firstSeasonId = seasonService.initializePilotSeason(email).seasonId();

                String reportUrl = "/api/clubs/me/calendar/season/report";

                // Une saison en cours n'a pas encore de bilan final.
                mockMvc.perform(get(reportUrl))
                                .andExpect(status().isConflict());

                // Terminer le championnat.
                // Le club du joueur gagne tous ses matchs 3-0.
                int updated = jdbc.update("""
                                UPDATE career_fixtures f
                                SET
                                    home_goals = CASE
                                        WHEN home.player_controlled THEN 3
                                        ELSE 0
                                    END,
                                    away_goals = CASE
                                        WHEN away.player_controlled THEN 3
                                        ELSE 0
                                    END
                                FROM career_teams home, career_teams away
                                WHERE f.season_id = ?
                                  AND f.cup_slot IS NULL
                                  AND home.id = f.home_team_id
                                  AND away.id = f.away_team_id
                                """,
                                firstSeasonId);

                assertEquals(56, updated);

                // Terminer la coupe nationale.
                long cupId = findNationalCupId(firstSeasonId);

                cupRounds.playRound(email, cupId, 1);
                cupRounds.playRound(email, cupId, 2);
                cupRounds.playRound(email, cupId, 3);

                // Vérifier les informations du bilan.
                mockMvc.perform(get(reportUrl))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.seasonId").value(firstSeasonId))
                                .andExpect(jsonPath("$.startsOn").value("2026-08-15"))
                                .andExpect(jsonPath("$.clubName").value("Coach FC"))
                                .andExpect(jsonPath("$.clubLeague.position").value(1))
                                .andExpect(jsonPath("$.clubLeague.points").value(42))
                                .andExpect(jsonPath("$.clubLeague.played").value(14))
                                .andExpect(jsonPath("$.leagueWinner").value("Coach FC"))
                                .andExpect(jsonPath("$.cup.winner").isString())
                                .andExpect(jsonPath("$.cup.result").isString())
                                .andExpect(jsonPath("$.trophies[0]").value("Ligue pilote"));

                // Commencer la saison 2027/28.
                long secondSeasonId = seasonService.startNextSeason(email).seasonId();

                assertTrue(secondSeasonId != firstSeasonId);

                // Le bilan actuel n'est plus disponible,
                // car la nouvelle saison est en cours.
                mockMvc.perform(get(reportUrl))
                                .andExpect(status().isConflict());

                // MAIS l'ancien bilan reste consultable !
                mockMvc.perform(get(
                                "/api/clubs/me/calendar/seasons/"
                                                + firstSeasonId
                                                + "/report"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.seasonId").value(firstSeasonId))
                                .andExpect(jsonPath("$.clubLeague.points").value(42))
                                .andExpect(jsonPath("$.leagueWinner").value("Coach FC"));

                // Vérifier que le club reste propriétaire des deux saisons.
                assertTrue(calendar.findSeasonForClub(
                                club.getId(), firstSeasonId).isPresent());

                assertTrue(calendar.findSeasonForClub(
                                club.getId(), secondSeasonId).isPresent());
        }

        @Test
        @WithMockUser(username = "report-security@test.fr")
        void refusesAccessToAnotherClubsSeasonReport()
                        throws Exception {

                User currentUser = users.saveAndFlush(
                                new User(
                                                "report-security",
                                                "report-security@test.fr",
                                                "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(
                                                currentUser,
                                                "Mon club",
                                                "Mon stade",
                                                "Montpellier",
                                                "France"));

                User otherUser = users.saveAndFlush(
                                new User(
                                                "other-report",
                                                "other-report@test.fr",
                                                "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(
                                                otherUser,
                                                "Autre club",
                                                "Autre stade",
                                                "Lyon",
                                                "France"));

                long otherSeasonId = seasonService
                                .initializePilotSeason("other-report@test.fr")
                                .seasonId();

                mockMvc.perform(get(
                                "/api/clubs/me/calendar/seasons/"
                                                + otherSeasonId
                                                + "/report"))
                                .andExpect(status().isNotFound());
        }

        @Test
        void preservesClubPlayersAndHistoryAcrossSeasons() {
                String email = "career-persistence@test.fr";

                User owner = users.saveAndFlush(
                                new User(
                                                "career-persistence",
                                                email,
                                                "hashedPassword"));

                Club club = new Club(
                                owner,
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                // Créer deux joueurs appartenant au club.
                var recruits = players.saveAllAndFlush(List.of(
                                new Player("Gardien test", "G", (short) 82),
                                new Player("Attaquant test", "BU", (short) 85)));

                club.applyPackRecruitment(Set.of(), recruits);
                club.applyBalanceChange(1250);
                club = clubs.saveAndFlush(club);

                long clubId = club.getId();
                stadiums.buyUpgrade(email, 2);

                Set<Long> playersBefore = clubs.findSquadPlayerIds(clubId);

                assertEquals(2, playersBefore.size());

                // Première saison : 2026/27.
                long firstSeasonId = seasonService.initializePilotSeason(email).seasonId();

                // Terminer le championnat et la coupe.
                finishLeagueRoundsThrough(firstSeasonId, 14);

                long cupId = findNationalCupId(firstSeasonId);

                cupRounds.playRound(email, cupId, 1);
                cupRounds.playRound(email, cupId, 2);
                cupRounds.playRound(email, cupId, 3);

                assertTrue(calendar.isSeasonCompleted(firstSeasonId));

                // Créer la saison suivante.
                long secondSeasonId = seasonService.startNextSeason(email).seasonId();
                assertEquals(250L, clubs.findByOwner_Email(email).orElseThrow().getBalance());
                assertEquals(2, clubs.findByOwner_Email(email).orElseThrow().getStadiumLevel());
                assertEquals(List.of(-1000L), jdbc.queryForList(
                                "SELECT amount FROM club_economy_transactions WHERE club_id = ?", Long.class, clubId));

                // Les saisons sont distinctes.
                assertTrue(firstSeasonId != secondSeasonId);

                // Le club conserve exactement ses joueurs.
                assertEquals(
                                playersBefore,
                                clubs.findSquadPlayerIds(clubId));

                // L'ancienne saison est toujours enregistrée.
                assertEquals(
                                firstSeasonId,
                                calendar.findSeasonId(
                                                clubId,
                                                LocalDate.of(2026, 8, 15))
                                                .orElseThrow());

                assertTrue(calendar.isSeasonCompleted(firstSeasonId));

                // Les résultats de 2026/27 sont conservés.
                var previousStanding = calendar
                                .findPilotLeagueStandings(firstSeasonId)
                                .stream()
                                .filter(CareerLeagueStanding::playerControlled)
                                .findFirst()
                                .orElseThrow();

                assertEquals(14, previousStanding.played());

                // La nouvelle saison commence avec zéro match joué.
                var newStanding = calendar
                                .findPilotLeagueStandings(secondSeasonId)
                                .stream()
                                .filter(CareerLeagueStanding::playerControlled)
                                .findFirst()
                                .orElseThrow();

                assertEquals(0, newStanding.played());

                // La saison courante est bien 2027/28.
                assertEquals(
                                LocalDate.of(2027, 8, 15),
                                calendar.findLatestSeason(clubId)
                                                .orElseThrow()
                                                .startsOn());
        }

        @Test
        void savesPlayerGoalsWithoutCountingThemTwice() {

                String email = "player-goals@test.fr";

                User owner = users.saveAndFlush(
                                new User(
                                                "player-goals",
                                                email,
                                                "hashedPassword"));

                Club club = new Club(
                                owner,
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                Player scorer = players.saveAndFlush(
                                new Player("Buteur test", "BU", (short) 85));

                club.applyPackRecruitment(Set.of(), List.of(scorer));
                clubs.saveAndFlush(club);

                long seasonId = seasonService.initializePilotSeason(email).seasonId();

                long matchId = calendar.findFirstPlayerMatch(seasonId)
                                .orElseThrow()
                                .matchId();

                // Le joueur marque deux buts.
                int firstInsert = playerMatchStats.saveGoals(
                                matchId,
                                scorer.getId(),
                                2);

                assertEquals(1, firstInsert);

                // Même opération répétée : aucun doublon.
                int secondInsert = playerMatchStats.saveGoals(
                                matchId,
                                scorer.getId(),
                                2);

                assertEquals(0, secondInsert);

                Integer storedGoals = jdbc.queryForObject("""
                                SELECT goals
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                  AND player_id = ?
                                """,
                                Integer.class,
                                matchId,
                                scorer.getId());

                assertEquals(2, storedGoals);

                Long totalRows = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                  AND player_id = ?
                                """,
                                Long.class,
                                matchId,
                                scorer.getId());

                assertEquals(1L, totalRows);
        }

        @Test
        void calculatesTopScorersSeparatelyForEachSeason() {

                String email = "top-scorers@test.fr";

                long firstSeasonId = createSeason("top-scorers");

                long clubId = clubs.findByOwner_Email(email)
                                .orElseThrow()
                                .getId();

                long leagueId = createCompetition(firstSeasonId);

                long teamId = createTeam(firstSeasonId, "Coach FC", true);
                long opponentId = createTeam(firstSeasonId, "Union Nord", false);

                insertFixture(
                                firstSeasonId,
                                leagueId,
                                1,
                                SEASON_START,
                                teamId,
                                opponentId);

                long firstMatchId = calendar
                                .findFirstPlayerMatch(firstSeasonId)
                                .orElseThrow()
                                .matchId();

                Player attacker = players.saveAndFlush(
                                new Player("Attaquant test", "BU", (short) 85));

                Player midfielder = players.saveAndFlush(
                                new Player("Milieu test", "MC", (short) 80));

                playerMatchStats.saveGoals(firstMatchId, attacker.getId(), 2);
                playerMatchStats.saveGoals(firstMatchId, midfielder.getId(), 1);

                // Vérifier le classement de 2026/27.
                var firstRanking = playerMatchStats
                                .findSeasonTopScorers(firstSeasonId);

                assertEquals(2, firstRanking.size());
                assertEquals(attacker.getId().longValue(),
                                firstRanking.get(0).playerId());
                assertEquals(2L, firstRanking.get(0).goals());
                assertEquals(1L, firstRanking.get(1).goals());

                // Créer une deuxième saison pour le même club.
                long secondSeasonId = calendar.insertSeason(
                                clubId,
                                SEASON_START.plusYears(1));

                long secondLeagueId = createCompetition(secondSeasonId);
                long secondTeamId = createTeam(secondSeasonId, "Coach FC", true);
                long secondOpponentId = createTeam(
                                secondSeasonId, "Union Nord", false);

                insertFixture(
                                secondSeasonId,
                                secondLeagueId,
                                1,
                                SEASON_START.plusYears(1),
                                secondTeamId,
                                secondOpponentId);

                long secondMatchId = calendar
                                .findFirstPlayerMatch(secondSeasonId)
                                .orElseThrow()
                                .matchId();

                playerMatchStats.saveGoals(
                                secondMatchId,
                                midfielder.getId(),
                                3);

                // En 2027/28, seul le milieu a marqué.
                var secondRanking = playerMatchStats
                                .findSeasonTopScorers(secondSeasonId);

                assertEquals(1, secondRanking.size());
                assertEquals(midfielder.getId().longValue(),
                                secondRanking.get(0).playerId());
                assertEquals(3L, secondRanking.get(0).goals());

                // Les statistiques de 2026/27 restent intactes.
                assertEquals(
                                firstRanking,
                                playerMatchStats.findSeasonTopScorers(firstSeasonId));
        }

        @Test
        @WithMockUser(username = "scorers-api@test.fr")
        void exposesScorersForTheCorrectClubAndSeason()
                        throws Exception {

                long firstSeasonId = createSeason("scorers-api");

                long clubId = clubs.findByOwner_Email("scorers-api@test.fr")
                                .orElseThrow()
                                .getId();

                long leagueId = createCompetition(firstSeasonId);
                long homeId = createTeam(firstSeasonId, "Coach FC", true);
                long awayId = createTeam(firstSeasonId, "Union Nord", false);

                insertFixture(
                                firstSeasonId,
                                leagueId,
                                1,
                                SEASON_START,
                                homeId,
                                awayId);

                long matchId = calendar.findFirstPlayerMatch(firstSeasonId)
                                .orElseThrow()
                                .matchId();

                Player scorer = players.saveAndFlush(
                                new Player("Buteur API", "BU", (short) 85));

                playerMatchStats.saveGoals(matchId, scorer.getId(), 2);

                String baseUrl = "/api/clubs/me/calendar";

                // Vérifier les statistiques de la saison courante.
                mockMvc.perform(get(baseUrl + "/season/scorers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].playerName").value("Buteur API"))
                                .andExpect(jsonPath("$[0].goals").value(2));

                // Créer une saison suivante sans aucun but.
                calendar.insertSeason(
                                clubId,
                                SEASON_START.plusYears(1));

                mockMvc.perform(get(baseUrl + "/season/scorers"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // Les buts de la saison précédente restent disponibles.
                String historyUrl = baseUrl + "/seasons/"
                                + firstSeasonId + "/scorers";

                mockMvc.perform(get(historyUrl))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].goals").value(2));

                // Créer un autre propriétaire de club.
                User otherUser = users.saveAndFlush(
                                new User(
                                                "scorers-other",
                                                "scorers-other@test.fr",
                                                "hashedPassword"));

                clubs.saveAndFlush(new Club(
                                otherUser,
                                "Autre FC",
                                "Autre stade",
                                "Lyon",
                                "France"));

                // Il ne peut pas consulter cette saison.
                mockMvc.perform(get(historyUrl)
                                .with(user("scorers-other@test.fr")))
                                .andExpect(status().isNotFound());
        }

        @Test
        void recordsQuickSimulationGoalsWithoutDuplicates() {

                String email = "quick-scorers@test.fr";

                User owner = users.saveAndFlush(
                                new User("quick-scorers", email, "hashedPassword"));

                Club club = new Club(
                                owner,
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                var positions = List.of(
                                "AG", "BU", "AD", "MC", "MDC", "MOC",
                                "DG", "DC", "DC", "DD", "G", "BU");

                var squad = players.saveAllAndFlush(
                                IntStream.range(0, positions.size())
                                                .mapToObj(index -> new Player(
                                                                "Joueur rapide " + index,
                                                                positions.get(index),
                                                                (short) 80))
                                                .toList());

                club.applyPackRecruitment(Set.of(), squad);
                club = clubs.saveAndFlush(club);

                long seasonId = seasonService.initializePilotSeason(email).seasonId();

                var fixture = calendar.findFirstPlayerMatch(seasonId)
                                .orElseThrow();

                long matchId = fixture.matchId();

                // Première simulation.
                var first = simulationService.playMatch(email, matchId);

                long expectedGoals = fixture.playerAtHome()
                                ? first.homeGoals()
                                : first.awayGoals();

                Long savedGoals = jdbc.queryForObject("""
                                SELECT COALESCE(SUM(goals), 0)
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                """,
                                Long.class,
                                matchId);

                assertEquals(expectedGoals, savedGoals);

                // Aucun buteur ne doit être extérieur au onze.
                Long invalidScorers = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_player_match_stats stats
                                LEFT JOIN club_lineup_slots lineup
                                  ON lineup.club_id = ?
                                 AND lineup.player_id = stats.player_id
                                WHERE stats.fixture_id = ?
                                  AND lineup.player_id IS NULL
                                """,
                                Long.class,
                                club.getId(),
                                matchId);

                assertEquals(0L, invalidScorers);

                // Répéter la simulation ne doit rien modifier.
                Long rowsBefore = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                """, Long.class, matchId);

                var repeated = simulationService.playMatch(email, matchId);

                Long rowsAfter = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                """, Long.class, matchId);

                assertEquals(first, repeated);
                assertEquals(rowsBefore, rowsAfter);
        }

        @Test
        void recordsCupSimulationGoalsWithoutDuplicates() {

                String email = "cup-scorers@test.fr";

                User owner = users.saveAndFlush(
                                new User("cup-scorers", email, "hashedPassword"));

                Club club = new Club(
                                owner,
                                "Coach FC",
                                "Coach Arena",
                                "Montpellier",
                                "France");

                var positions = List.of(
                                "AG", "BU", "AD", "MC", "MDC", "MOC",
                                "DG", "DC", "DC", "DD", "G", "BU");

                var squad = players.saveAllAndFlush(
                                IntStream.range(0, positions.size())
                                                .mapToObj(index -> new Player(
                                                                "Joueur coupe " + index,
                                                                positions.get(index),
                                                                (short) 80))
                                                .toList());

                club.applyPackRecruitment(Set.of(), squad);
                club = clubs.saveAndFlush(club);

                long seasonId = seasonService.initializePilotSeason(email).seasonId();

                // Terminer les quatre premières journées de championnat.
                finishLeagueRoundsThrough(seasonId, 4);

                // Le prochain match doit être un quart de finale.
                var fixture = calendar.findFirstPlayerMatch(seasonId)
                                .orElseThrow();

                assertEquals("NATIONAL_CUP", fixture.competitionCode());

                long matchId = fixture.matchId();

                // Simuler le match de coupe.
                var result = simulationService.playMatch(email, matchId);

                long expectedGoals = fixture.playerAtHome()
                                ? result.homeGoals()
                                : result.awayGoals();

                Long savedGoals = jdbc.queryForObject("""
                                SELECT COALESCE(SUM(goals), 0)
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                """,
                                Long.class,
                                matchId);

                assertEquals(expectedGoals, savedGoals);

                // Tous les buteurs doivent appartenir au onze enregistré.
                Long invalidScorers = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM career_player_match_stats stats
                                LEFT JOIN club_lineup_slots lineup
                                  ON lineup.club_id = ?
                                 AND lineup.player_id = stats.player_id
                                WHERE stats.fixture_id = ?
                                  AND lineup.player_id IS NULL
                                """,
                                Long.class,
                                club.getId(),
                                matchId);

                assertEquals(0L, invalidScorers);

                // Capturer les statistiques avant une deuxième simulation.
                var before = jdbc.query("""
                                SELECT player_id, goals
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                ORDER BY player_id
                                """,
                                (row, index) -> row.getLong("player_id") + ":"
                                                + row.getInt("goals"),
                                matchId);

                // Répéter la requête ne doit pas modifier le résultat.
                var repeated = simulationService.playMatch(email, matchId);

                var after = jdbc.query("""
                                SELECT player_id, goals
                                FROM career_player_match_stats
                                WHERE fixture_id = ?
                                ORDER BY player_id
                                """,
                                (row, index) -> row.getLong("player_id") + ":"
                                                + row.getInt("goals"),
                                matchId);

                assertEquals(result, repeated);
                assertEquals(before, after);
        }

        @Test
        @WithMockUser(username = "live-resume-ratings@test.fr")
        void persistsEffectiveRatingsAcrossTwoLiveSubstitutions()
                        throws Exception {

                String email = "live-resume-ratings@test.fr";

                User owner = users.saveAndFlush(
                                new User("live-resume-ratings", email, "hashedPassword"));

                Club club = new Club(
                                owner, "Coach FC", "Coach Arena",
                                "Montpellier", "France");

                // 11 titulaires, puis deux remplaçants :
                // un AD noté 90 et un MC noté 84.
                var squad = players.saveAllAndFlush(
                                IntStream.range(0, 13)
                                                .mapToObj(index -> {
                                                        String position = index < 11
                                                                        ? LineupFormation.POSITIONS.get(index)
                                                                        : index == 11 ? "AD" : "MC";

                                                        short rating = (short) (index == 11 ? 90
                                                                        : index == 12 ? 84 : 80);

                                                        return new Player(
                                                                        "Joueur test " + index,
                                                                        position,
                                                                        rating);
                                                })
                                                .toList());

                club.applyPackRecruitment(Set.of(), squad);
                clubs.saveAndFlush(club);

                // Imposer un onze connu et reproductible.
                lineups.saveMyLineup(
                                email,
                                IntStream.range(0, 11)
                                                .mapToObj(index -> new LineupSlot(
                                                                index,
                                                                squad.get(index).getId()))
                                                .toList());

                long seasonId = seasonService.initializePilotSeason(email).seasonId();

                var fixture = calendar.findFirstPlayerMatch(seasonId)
                                .orElseThrow();

                long matchId = fixture.matchId();

                String liveUrl = "/api/clubs/me/calendar/matches/"
                                + matchId + "/live";

                String side = fixture.playerAtHome()
                                ? "home"
                                : "away";

                String ownLineupPath = fixture.playerAtHome()
                                ? "$.homeLineup"
                                : "$.awayLineup";

                long originalId = squad.get(3).getId();
                long wingerId = squad.get(11).getId();
                long midfielderId = squad.get(12).getId();

                // 1. Démarrer le match.
                var response = mockMvc.perform(post(liveUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(0))
                                .andExpect(jsonPath("$." + side + ".effectiveStarters").doesNotHaveJsonPath())
                                .andReturn().getResponse();
                var publicSquad = json.readTree(response.getContentAsString()).path(side).path("squad");
                var winger = java.util.stream.StreamSupport.stream(publicSquad.spliterator(), false)
                                .filter(player -> player.path("id").asLong() == wingerId)
                                .findFirst().orElseThrow();
                assertEquals(90, winger.path("overallRating").asInt());
                assertEquals("AD", winger.path("position").asText());
                assertEquals(squad.get(11).getCardTier().name(), winger.path("cardTier").asText());

                // Vérifier que le poste MC est sauvegardé.
                String kickoffJson = jdbc.queryForObject("""
                                SELECT kickoff::text
                                FROM career_live_match_sessions
                                WHERE fixture_id = ?
                                """, String.class, matchId);

                var kickoff = json.readTree(kickoffJson);

                assertEquals(
                                "MC",
                                kickoff.path(side)
                                                .path("assignedPositions")
                                                .get(3).asText());

                initializeLiveProgressWithSeed(
                                matchId,
                                seedWithoutCards());
                mockMvc.perform(post(liveUrl + "/advance")
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"targetMinute\":15}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(15));

                // 3. Premier remplacement : MC 80 -> AD 90.
                String firstBody = """
                                {
                                    "expectedMinute": 15,
                                    "outgoingPlayerId": %d,
                                    "incomingPlayerId": %d
                                }
                                """.formatted(originalId, wingerId);

                mockMvc.perform(post(liveUrl + "/substitutions")
                                .with(csrf())
                                .contentType("application/json")
                                .content(firstBody))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath(
                                                ownLineupPath + ".starterIds[3]")
                                                .value(wingerId))
                                .andExpect(jsonPath(ownLineupPath + ".effectiveRatings").doesNotHaveJsonPath());

                // Vérifier la note réellement enregistrée en base.
                String firstProgressJson = jdbc.queryForObject("""
                                SELECT progress::text
                                FROM career_live_match_sessions
                                WHERE fixture_id = ?
                                """, String.class, matchId);

                var firstProgress = json.readTree(firstProgressJson);

                assertEquals(
                                83,
                                firstProgress.path("state")
                                                .path(side)
                                                .path("starters")
                                                .get(3)
                                                .path("rating")
                                                .asInt());

                // 4. Recharger le match depuis PostgreSQL.
                mockMvc.perform(get(liveUrl + "/progress"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(15))
                                .andExpect(jsonPath(
                                                ownLineupPath + ".starterIds[3]")
                                                .value(wingerId));

                // 5. Avancer jusqu'à la 30e minute.
                mockMvc.perform(post(liveUrl + "/advance")
                                .with(csrf())
                                .contentType("application/json")
                                .content("{\"targetMinute\":30}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(30));

                // 6. Deuxième remplacement : AD 90 -> MC 84.
                String secondBody = """
                                {
                                    "expectedMinute": 30,
                                    "outgoingPlayerId": %d,
                                    "incomingPlayerId": %d
                                }
                                """.formatted(wingerId, midfielderId);

                mockMvc.perform(post(liveUrl + "/substitutions")
                                .with(csrf())
                                .contentType("application/json")
                                .content(secondBody))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath(
                                                ownLineupPath + ".starterIds[3]")
                                                .value(midfielderId));

                // 7. Vérifier le deuxième état sauvegardé.
                String secondProgressJson = jdbc.queryForObject("""
                                SELECT progress::text
                                FROM career_live_match_sessions
                                WHERE fixture_id = ?
                                """, String.class, matchId);

                var secondProgress = json.readTree(secondProgressJson);

                assertEquals(
                                84,
                                secondProgress.path("state")
                                                .path(side)
                                                .path("starters")
                                                .get(3)
                                                .path("rating")
                                                .asInt());

                int endMinute = kickoff.path("endMinute").asInt();

                assertTrue(endMinute >= 93 && endMinute <= 99);

                // Terminer le match à la minute réellement enregistrée.
                String finalResponse = mockMvc.perform(
                                post(liveUrl + "/advance")
                                                .with(csrf())
                                                .contentType("application/json")
                                                .content(
                                                                "{\"targetMinute\":%d}".formatted(endMinute)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(endMinute))
                                .andExpect(jsonPath("$.finished").value(true))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                var finalProgress = json.readTree(finalResponse);

                mockMvc.perform(post(liveUrl + "/finish")
                                .with(csrf()))
                                .andExpect(status().isOk());

                // 9. Le résultat doit être officiellement enregistré.
                var storedScore = jdbc.queryForMap("""
                                SELECT home_goals, away_goals
                                FROM career_fixtures
                                WHERE id = ?
                                """, matchId);

                assertEquals(
                                finalProgress.path("homeGoals").asInt(),
                                storedScore.get("home_goals"));

                assertEquals(
                                finalProgress.path("awayGoals").asInt(),
                                storedScore.get("away_goals"));
        }

        @Test
        void createsSeason2029WithoutLeagueCupDateConflict() {

                String email = "season-2029-regression@test.fr";

                User owner = users.saveAndFlush(
                                new User("season-2029-regression",
                                                email, "hashedPassword"));

                Club club = clubs.saveAndFlush(
                                new Club(owner, "Coach FC", "Coach Arena",
                                                "Montpellier", "France"));

                long seasonId = seasonService.initializePilotSeason(email).seasonId();

                // Terminer les saisons 2026/27, 2027/28 et 2028/29.
                for (int year = 2026; year <= 2028; year++) {

                        finishLeagueRoundsThrough(seasonId, 14);

                        long cupId = findNationalCupId(seasonId);

                        cupRounds.playRound(email, cupId, 1);
                        cupRounds.playRound(email, cupId, 2);
                        cupRounds.playRound(email, cupId, 3);

                        assertTrue(calendar.isSeasonCompleted(seasonId));

                        seasonId = seasonService.startNextSeason(email)
                                        .seasonId();
                }

                // La saison 2029/30 a bien été créée.
                var current = calendar.findLatestSeason(club.getId())
                                .orElseThrow();

                assertEquals(
                                LocalDate.of(2029, 8, 15),
                                current.startsOn());

                // Le championnat commence le samedi.
                var firstMatch = calendar.findFirstPlayerMatch(seasonId)
                                .orElseThrow();

                assertEquals(
                                LocalDate.of(2029, 8, 18),
                                firstMatch.scheduledOn());

                // Les quarts de finale se jouent le mercredi.
                long cupId = findNationalCupId(seasonId);

                var quarters = calendar.findNationalCupRound(seasonId, cupId, 1);

                assertEquals(4, quarters.size());

                assertTrue(quarters.stream()
                                .allMatch(quarter -> quarter.scheduledOn().getDayOfWeek() == DayOfWeek.WEDNESDAY));

                assertEquals(
                                LocalDate.of(2029, 9, 12),
                                quarters.getFirst().scheduledOn());
        }

        private void initializeLiveProgressWithSeed(
                        long matchId,
                        long seed) {

                String kickoffJson = jdbc.queryForObject("""
                                SELECT kickoff::text
                                FROM career_live_match_sessions
                                WHERE fixture_id = ?
                                """,
                                String.class,
                                matchId);

                var kickoff = json.readValue(
                                kickoffJson,
                                LiveMatchSessionService.Kickoff.class);

                var engine = new LiveMatchEngine();

                var state = engine.start(
                                LiveMatchSessionService.toLineup(kickoff.home()),
                                LiveMatchSessionService.toLineup(kickoff.away()),
                                kickoff.endMinute());

                String progressJson = json.writeValueAsString(
                                java.util.Map.of(
                                                "seed", seed,
                                                "state", state));

                jdbc.update("""
                                UPDATE career_live_match_sessions
                                SET progress = CAST(? AS jsonb)
                                WHERE fixture_id = ?
                                """,
                                progressJson,
                                matchId);
        }

        private static long seedWithoutCards() {

                for (long seed = 0; seed < 100_000; seed++) {

                        boolean containsCard = false;

                        for (int minute = 1; minute <= 99; minute++) {

                                long minuteSeed = seed ^ (0x9E3779B97F4A7C15L * minute);

                                double initiative = new SplittableRandom(minuteSeed)
                                                .nextDouble();

                                if (initiative >= 0.953) {
                                        containsCard = true;
                                        break;
                                }
                        }

                        if (!containsCard) {
                                return seed;
                        }
                }

                throw new AssertionError(
                                "Impossible de trouver une graine sans carton.");
        }

        private static long seedWithDirectRedCard(
                        boolean playerAtHome) {

                int expectedSide = playerAtHome ? 0 : 1;

                for (long seed = 0; seed < 100_000; seed++) {

                        long minuteSeed = seed ^ 0x9E3779B97F4A7C15L;

                        var random = new SplittableRandom(minuteSeed);

                        if (random.nextDouble() >= 0.998
                                        && random.nextInt(2) == expectedSide
                                        && random.nextInt(11) == 1) {

                                return seed;
                        }
                }

                throw new AssertionError(
                                "Impossible de trouver une graine avec carton rouge.");
        }

        @Test
        @WithMockUser(username = "live-dismissal@test.fr")
        void persistsRedCardAndReducedLineupAcrossLiveRequests()
                        throws Exception {

                String email = "live-dismissal@test.fr";

                User owner = users.saveAndFlush(
                                new User(
                                                "live-dismissal",
                                                email,
                                                "hashedPassword"));

                createPlayableClub(owner, "live-dismissal");

                long seasonId = seasonService
                                .initializePilotSeason(email)
                                .seasonId();

                var fixture = calendar
                                .findFirstPlayerMatch(seasonId)
                                .orElseThrow();

                long matchId = fixture.matchId();

                boolean playerAtHome = fixture.playerAtHome();

                String side = playerAtHome ? "home" : "away";

                String eventSide = playerAtHome ? "HOME" : "AWAY";

                String ownLineupPath = playerAtHome
                                ? "$.homeLineup"
                                : "$.awayLineup";

                String opponentLineupPath = playerAtHome
                                ? "$.awayLineup"
                                : "$.homeLineup";

                String liveUrl = "/api/clubs/me/calendar/matches/"
                                + matchId + "/live";

                // 1. Démarrer une véritable session de match.
                String kickoffResponse = mockMvc.perform(
                                post(liveUrl).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(0))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                var kickoff = json.readTree(kickoffResponse);

                long dismissedPlayerId = kickoff
                                .path(side)
                                .path("starterIds")
                                .get(1)
                                .asLong();

                // 2. Imposer une graine qui produit un rouge direct.
                initializeLiveProgressWithSeed(
                                matchId,
                                seedWithDirectRedCard(playerAtHome));

                // 3. Simuler la première minute du match.
                String firstProgress = mockMvc.perform(
                                post(liveUrl + "/advance")
                                                .with(csrf())
                                                .contentType("application/json")
                                                .content("{\"targetMinute\":1}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(1))
                                .andExpect(jsonPath("$.finished").value(false))
                                .andExpect(jsonPath("$.events.length()").value(1))
                                .andExpect(jsonPath("$.events[0].type")
                                                .value("RED_CARD"))
                                .andExpect(jsonPath("$.events[0].side")
                                                .value(eventSide))
                                .andExpect(jsonPath("$.events[0].playerId")
                                                .value(dismissedPlayerId))
                                .andExpect(jsonPath(
                                                ownLineupPath + ".starterIds.length()")
                                                .value(10))
                                .andExpect(jsonPath(
                                                opponentLineupPath + ".starterIds.length()")
                                                .value(11))
                                .andExpect(jsonPath(
                                                ownLineupPath + ".substitutionsRemaining")
                                                .value(5))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                // 4. Vérifier les données sauvegardées dans PostgreSQL.
                String storedProgress = jdbc.queryForObject("""
                                SELECT progress::text
                                FROM career_live_match_sessions
                                WHERE fixture_id = ?
                                """,
                                String.class,
                                matchId);

                var storedState = json.readTree(storedProgress)
                                .path("state");

                assertEquals(
                                10,
                                storedState.path(side)
                                                .path("starters")
                                                .size());

                assertEquals(
                                "RED_CARD",
                                storedState.path("events")
                                                .get(0)
                                                .path("type")
                                                .asText());

                assertEquals(
                                dismissedPlayerId,
                                storedState.path("events")
                                                .get(0)
                                                .path("playerId")
                                                .asLong());

                // 5. Vérifier que le joueur expulsé n'est
                // ni sur le terrain ni sur le banc.
                var storedLineup = storedState.path(side);

                for (var player : storedLineup.path("starters")) {

                        assertNotEquals(
                                        dismissedPlayerId,
                                        player.path("id").asLong());
                }

                for (var player : storedLineup.path("bench")) {

                        assertNotEquals(
                                        dismissedPlayerId,
                                        player.path("id").asLong());
                }

                // 6. Recharger le match via l'API.
                String restoredProgress = mockMvc.perform(
                                get(liveUrl + "/progress"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(1))
                                .andExpect(jsonPath(
                                                ownLineupPath + ".starterIds.length()")
                                                .value(10))
                                .andExpect(jsonPath("$.events[0].type")
                                                .value("RED_CARD"))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                assertEquals(firstProgress, restoredProgress);

                // 7. Répéter la demande d'avancement.
                // Le carton ne doit pas être attribué une deuxième fois.
                String repeatedProgress = mockMvc.perform(
                                post(liveUrl + "/advance")
                                                .with(csrf())
                                                .contentType("application/json")
                                                .content("{\"targetMinute\":1}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.events.length()").value(1))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                assertEquals(firstProgress, repeatedProgress);

                // 8. Essayer de remplacer le joueur expulsé.
                long incomingId = storedLineup.path("bench")
                                .get(0)
                                .path("id")
                                .asLong();

                String invalidSubstitution = """
                                {
                                    "expectedMinute": 1,
                                    "outgoingPlayerId": %d,
                                    "incomingPlayerId": %d
                                }
                                """.formatted(
                                dismissedPlayerId,
                                incomingId);

                mockMvc.perform(
                                post(liveUrl + "/substitutions")
                                                .with(csrf())
                                                .contentType("application/json")
                                                .content(invalidSubstitution))
                                .andExpect(status().isBadRequest());

                // 9. Vérifier que le match peut continuer.
                String nextProgress = mockMvc.perform(
                                post(liveUrl + "/advance")
                                                .with(csrf())
                                                .contentType("application/json")
                                                .content("{\"targetMinute\":2}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.minute").value(2))
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                var nextState = json.readTree(nextProgress);

                for (var event : nextState.path("events")) {

                        if (event.path("minute").asInt() > 1
                                        && eventSide.equals(
                                                        event.path("side").asText())) {

                                assertNotEquals(
                                                dismissedPlayerId,
                                                event.path("playerId").asLong());
                        }
                }
        }

        @Test
        void returnsEmptyHistoryForClubWithoutSeason() {

                User owner = users.saveAndFlush(
                                new User(
                                                "history-empty",
                                                "history-empty@test.fr",
                                                "hashedPassword"));

                Club club = clubs.saveAndFlush(
                                new Club(
                                                owner,
                                                "Coach FC",
                                                "Coach Arena",
                                                "Montpellier",
                                                "France"));

                var history = clubHistory.findHistoryStats(club.getId());

                assertEquals(0L, history.seasons());
                assertEquals(0L, history.wins());
                assertEquals(0L, history.goalsFor());
                assertEquals(0L, history.goalsAgainst());
        }

        @Test
        void aggregatesHomeAndAwayResultsInClubHistory() {

                long seasonId = createSeason("history-results");

                long clubId = jdbc.queryForObject("""
                                SELECT club_id
                                FROM career_seasons
                                WHERE id = ?
                                """, Long.class, seasonId);

                long competitionId = createCompetition(seasonId);

                long playerTeam = createTeam(
                                seasonId, "Coach FC", true);

                long opponent = createTeam(
                                seasonId, "Adversaire", false);

                insertFixture(
                                seasonId,
                                competitionId,
                                1,
                                SEASON_START,
                                playerTeam,
                                opponent);

                insertFixture(
                                seasonId,
                                competitionId,
                                2,
                                SEASON_START.plusWeeks(1),
                                opponent,
                                playerTeam);

                insertFixture(
                                seasonId,
                                competitionId,
                                3,
                                SEASON_START.plusWeeks(2),
                                playerTeam,
                                opponent);

                // Victoire à domicile : 3-1.
                setStandingTestScore(
                                competitionId, 1, playerTeam, 3, 1);

                // Victoire à l'extérieur : 0-2.
                setStandingTestScore(
                                competitionId, 2, opponent, 0, 2);

                // Le troisième match reste non joué.

                var history = clubHistory.findHistoryStats(clubId);

                assertEquals(1L, history.seasons());
                assertEquals(2L, history.wins());
                assertEquals(5L, history.goalsFor());
                assertEquals(1L, history.goalsAgainst());
        }

        @Test
        void aggregatesMultipleSeasonsWithoutIncludingOtherClubs() {

                long firstSeason = createSeason("history-multiple");

                long clubId = jdbc.queryForObject("""
                                SELECT club_id
                                FROM career_seasons
                                WHERE id = ?
                                """, Long.class, firstSeason);

                long secondSeason = jdbc.queryForObject("""
                                INSERT INTO career_seasons (club_id, starts_on)
                                VALUES (?, ?)
                                RETURNING id
                                """,
                                Long.class,
                                clubId,
                                SEASON_START.plusYears(1));

                long otherSeason = createSeason("history-other");

                for (long seasonId : List.of(
                                firstSeason,
                                secondSeason,
                                otherSeason)) {

                        long competitionId = createCompetition(seasonId);

                        long playerTeam = createTeam(
                                        seasonId, "Club joueur", true);

                        long opponent = createTeam(
                                        seasonId, "Adversaire", false);

                        insertFixture(
                                        seasonId,
                                        competitionId,
                                        1,
                                        SEASON_START,
                                        playerTeam,
                                        opponent);

                        setStandingTestScore(
                                        competitionId, 1, playerTeam, 3, 1);
                }

                var history = clubHistory.findHistoryStats(clubId);

                assertEquals(2L, history.seasons());
                assertEquals(2L, history.wins());
                assertEquals(6L, history.goalsFor());
                assertEquals(2L, history.goalsAgainst());
        }

        @Test
        void returnsNoTrophiesForNewClub() {

                User owner = users.saveAndFlush(
                                new User(
                                                "history-no-trophies",
                                                "history-no-trophies@test.fr",
                                                "hashedPassword"));

                Club club = clubs.saveAndFlush(
                                new Club(
                                                owner,
                                                "Coach FC",
                                                "Coach Arena",
                                                "Montpellier",
                                                "France"));

                var trophies = clubHistoryService.findTrophyCounts(club.getId());

                assertEquals(0L, trophies.championsLeague());
                assertEquals(0L, trophies.europaLeague());
                assertEquals(0L, trophies.league());
                assertEquals(0L, trophies.nationalCup());
        }

        @Test
        void countsCompletedLeagueTitleAndPreservesItAcrossSeasons() {

                long seasonId = createSeason("history-league-title");

                long clubId = jdbc.queryForObject("""
                                SELECT club_id
                                FROM career_seasons
                                WHERE id = ?
                                """, Long.class, seasonId);

                long leagueId = createCompetition(seasonId);

                long playerTeam = createTeam(
                                seasonId, "Coach FC", true);

                long opponent = createTeam(
                                seasonId, "Adversaire", false);

                insertFixture(
                                seasonId,
                                leagueId,
                                1,
                                SEASON_START,
                                playerTeam,
                                opponent);

                long cupId = calendar.insertCompetition(
                                seasonId,
                                "NATIONAL_CUP",
                                "Coupe nationale");

                calendar.insertNationalCupFixture(
                                seasonId,
                                cupId,
                                3,
                                1,
                                SEASON_START.plusWeeks(2),
                                playerTeam,
                                opponent);

                // Le club remporte son match de championnat.

                setStandingTestScore(
                                leagueId, 1, playerTeam, 3, 0);

                // La saison n'est pas encore terminée.

                assertTrue(calendar.findLatestLeagueTitleBefore(clubId, SEASON_START.plusYears(1)).isEmpty());
                assertEquals(
                                0L,
                                clubHistoryService.findTrophyCounts(clubId).league());

                // Le club perd la finale de coupe nationale.

                setStandingTestScore(
                                cupId, 3, playerTeam, 0, 1);

                assertTrue(calendar.isSeasonCompleted(seasonId));
                assertTrue(calendar.findLatestLeagueTitleBefore(clubId, SEASON_START).isEmpty());
                assertEquals(SEASON_START,
                                calendar.findLatestLeagueTitleBefore(clubId, SEASON_START.plusYears(1)).orElseThrow());

                var trophies = clubHistoryService.findTrophyCounts(clubId);

                assertEquals(1L, trophies.league());
                assertEquals(0L, trophies.nationalCup());

                // Création d'une nouvelle saison.

                String email = "history-league-title@test.fr";
                long nextSeasonId = seasonService.startNextSeason(email).seasonId();
                assertEquals(0L, awardCount(seasonId));
                long firstMatchId = calendar.findFirstPlayerMatch(nextSeasonId).orElseThrow().matchId();
                assertEquals(1, calendar.saveFixtureScore(firstMatchId, 0, 0));
                clubNewsService.publishMatchResult(email, nextSeasonId, firstMatchId);
                var newsInNewSeason = clubNews.findLatest(clubId, 10);
                assertEquals(1, newsInNewSeason.size());
                assertEquals(ClubNewsRepository.Category.MATCH, newsInNewSeason.getFirst().category());

                var updated = clubHistoryService.findTrophyCounts(clubId);

                assertEquals(1L, updated.league());
                assertEquals(0L, updated.nationalCup());
                var titleSeasons = clubHistoryService.findTrophySeasons(clubId);

                assertEquals(1, titleSeasons.league().size());

                var title = titleSeasons.league().getFirst();

                assertEquals(seasonId, title.seasonId());
                assertEquals(SEASON_START, title.startsOn());

                assertTrue(titleSeasons.nationalCup().isEmpty());
        }

        @Test
        void publishesCupLeagueAndDoubleOnlyWhenOfficial() {
                String email = "news-official-double@test.fr";
                long seasonId = createSeason("news-official-double");
                long clubId = clubs.findByOwner_Email(email).orElseThrow().getId();
                long playerTeam = createTeam(seasonId, "Coach FC", true);
                long opponent = createTeam(seasonId, "Adversaire", false);
                long league = createCompetition(seasonId);
                insertFixture(seasonId, league, 1, SEASON_START, playerTeam, opponent);
                long cup = calendar.insertCompetition(seasonId, "NATIONAL_CUP", "Coupe nationale");
                calendar.insertNationalCupFixture(seasonId, cup, 3, 1,
                                SEASON_START.plusWeeks(1), playerTeam, opponent);

                long leagueMatchId = calendar.findRoundFixtureIds(seasonId, league, 1).getFirst();
                assertEquals(1, calendar.saveFixtureScore(leagueMatchId, 3, 0));
                clubNewsService.publishMatchResult(email, seasonId, leagueMatchId);
                assertTrue(clubNews.findLatest(clubId, 10).stream()
                                .noneMatch(article -> article.category() == ClubNewsRepository.Category.TROPHY));

                long finalId = calendar.findRoundFixtureIds(seasonId, cup, 3).getFirst();
                setStandingTestScore(cup, 3, playerTeam, 1, 0);
                clubNewsService.publishMatchResult(email, seasonId, finalId);
                clubNewsService.publishMatchResult(email, seasonId, finalId);
                var trophies = clubNews.findLatest(clubId, 10).stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.TROPHY)
                                .toList();
                assertEquals(3, trophies.size());
                assertTrue(trophies.stream().anyMatch(a -> a.title().contains("coupe nationale")));
                assertTrue(trophies.stream().anyMatch(a -> a.title().contains("champion national")));
                assertTrue(trophies.stream().anyMatch(a -> a.title().contains("doublé")));
                assertTrue(trophies.stream().allMatch(a -> a.date().equals(SEASON_START.plusWeeks(1))));
        }

        @Test
        void publishesCupBeforeTheLastLeagueRoundAndDoubleAtSeasonEnd() {
                String email = "news-early-cup@test.fr";
                long season = createSeason("news-early-cup");
                long clubId = clubs.findByOwner_Email(email).orElseThrow().getId();
                long own = createTeam(season, "Coach FC", true);
                long other = createTeam(season, "Adversaire", false);
                long league = createCompetition(season);
                long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe nationale");
                LocalDate cupDate = SEASON_START.plusWeeks(1);
                LocalDate end = cupDate.plusWeeks(1);
                calendar.insertNationalCupFixture(season, cup, 3, 1, cupDate, own, other);
                insertFixture(season, league, 1, end, own, other);
                long finalId = calendar.findRoundFixtureIds(season, cup, 3).getFirst();
                setStandingTestScore(cup, 3, own, 1, 0);
                clubNewsService.publishMatchResult(email, season, finalId);
                var first = clubNews.findLatest(clubId, 10).stream()
                                .filter(a -> a.category() == ClubNewsRepository.Category.TROPHY).toList();
                assertEquals(1, first.size());
                assertEquals(cupDate, first.getFirst().date());

                long lastId = calendar.findRoundFixtureIds(season, league, 1).getFirst();
                assertEquals(1, calendar.saveFixtureScore(lastId, 2, 0));
                clubNewsService.publishMatchResult(email, season, lastId);
                var trophies = clubNews.findLatest(clubId, 10).stream()
                                .filter(a -> a.category() == ClubNewsRepository.Category.TROPHY).toList();
                assertEquals(3, trophies.size());
                assertEquals(first.getFirst(), trophies.getLast());
                assertTrue(trophies.stream().anyMatch(a -> a.date().equals(end) && a.title().contains("doublé")));
                assertTrue(trophies.stream().anyMatch(a -> a.date().equals(end) && a.title().contains("champion")));
        }

        @Test
        void recordsBothSidesOfEveryQuickCupMatchOnce() {
                String email = "cup-complete-stats@test.fr";
                createPlayableClub(users.saveAndFlush(new User("cup-complete-stats", email, "hashedPassword")),
                                "cup-complete-stats");
                long season = seasonService.initializePilotSeason(email).seasonId();
                finishLeagueRoundsThrough(season, 4);
                var fixture = calendar.findFirstPlayerMatch(season).orElseThrow();
                assertEquals("NATIONAL_CUP", fixture.competitionCode());
                var result = simulationService.playMatch(email, fixture.matchId());
                assertEquals(result, simulationService.playMatch(email, fixture.matchId()));
                assertRoundPerformances(season, "NATIONAL_CUP", 1, 4);
                int goals = fixture.playerAtHome() ? result.homeGoals() : result.awayGoals();
                assertEquals(goals, playerMatchStats.findMatchScorers(fixture.matchId()).stream()
                                .mapToLong(CareerPlayerMatchStatsRepository.PlayerGoals::goals).sum());
        }

        @Test
        void ranksTheSamePlayerAcrossNameAndPositionChangesWithoutMergingIdenticalNamesOrNumbers() {
                long season = createSeason("award-catalog-change");
                long own = createTeam(season, "Coach FC", true);
                long rival = createTeam(season, "FC Valmont", false);
                long league = createCompetition(season);
                LocalDate first = SEASON_START;
                LocalDate second = first.plusWeeks(1);
                insertFixture(season, league, 1, first, own, rival);
                insertFixture(season, league, 2, second, own, rival);
                var cataloguePlayer = players.saveAndFlush(new Player("Original", "BU", (short) 80));
                long number = cataloguePlayer.getId();
                long otherNumber = number + 1;
                var fixtures = matchPerformances.findMatches(List.of(
                                saveAwardFixture(season, league, 1, own, 2),
                                saveAwardFixture(season, league, 2, own, 1)));
                assertTrue(matchPerformances.insert(fixtures.getFirst(), "QUICK", List.of(
                                new CareerMatchPerformanceRepository.Performance(number, "Original", "BU", 90, 2, null),
                                new CareerMatchPerformanceRepository.Performance(otherNumber, "Corrigé", "DC", 90, 0, null)),
                                List.of(new CareerMatchPerformanceRepository.Performance(number, "Corrigé", "DC", 90, 0, null))));
                assertTrue(matchPerformances.insert(fixtures.getLast(), "LIVE", List.of(
                                new CareerMatchPerformanceRepository.Performance(number, "Corrigé", "DC", 30, 1, null),
                                new CareerMatchPerformanceRepository.Performance(otherNumber, "Corrigé", "DC", 90, 0, null)),
                                List.of(new CareerMatchPerformanceRepository.Performance(number, "Corrigé", "DC", 90, 0, null))));

                long otherSeason = createSeason("award-catalog-other");
                long otherLeague = createCompetition(otherSeason);
                long otherOwn = createTeam(otherSeason, "Coach FC", true);
                long otherRival = createTeam(otherSeason, "FC Valmont", false);
                insertFixture(otherSeason, otherLeague, 1, first, otherOwn, otherRival);
                var otherMatch = matchPerformances.findMatch(saveAwardFixture(otherSeason, otherLeague, 1, otherOwn, 20));
                assertTrue(matchPerformances.insert(otherMatch, "QUICK",
                                List.of(new CareerMatchPerformanceRepository.Performance(number, "Corrigé", "DC", 90, 20, null)),
                                List.of(new CareerMatchPerformanceRepository.Performance(number, "Corrigé", "DC", 90, 0, null))));

                var ranking = careerAwards.rankings(season, league, first, second.plusDays(1),
                                null, null, false, 2, 120, false);
                assertEquals(List.of(own, own, rival), ranking.stream().map(CareerAwardRepository.Candidate::teamId).toList());
                assertEquals(List.of(number, otherNumber, number),
                                ranking.stream().map(CareerAwardRepository.Candidate::number).toList());
                var winner = ranking.getFirst();
                assertEquals("Corrigé", winner.name());
                assertEquals("DC", winner.position());
                assertEquals(2, winner.appearances());
                assertEquals(3, winner.goals());
                assertEquals(16, winner.points());
                assertTrue(careerAwards.rankings(season, league, first, second.plusDays(1),
                                null, null, false, 2, 121, false).stream().noneMatch(
                                        candidate -> candidate.teamId() == own && candidate.number() == number));
                assertEquals(winner, careerAwards.rankings(season, league, first, second.plusDays(1),
                                null, null, false, 1, 0, true).getFirst());

                competitionJournal.afterLeagueRound(fixtures.getLast());
                var period = first.withDayOfMonth(1);
                assertAward(season, "month", period, own, "Corrigé", second, 16);
                assertAward(season, "player-of-season", first, own, "Corrigé", second, 16);
                assertAward(season, "top-scorer", first, own, "Corrigé", second, 16);
                jdbc.update("""
                                UPDATE career_match_performances SET player_name = 'Nouvelle correction'
                                WHERE team_id = ? AND player_number = ?
                                """, own, number);
                competitionJournal.afterLeagueRound(fixtures.getLast());
                assertEquals(3L, awardCount(season));
                assertAward(season, "player-of-season", first, own, "Corrigé", second, 16);
        }

        private long saveAwardFixture(long season, long league, int round, long own, int goals) {
                long fixture = calendar.findRoundFixtureIds(season, league, round).getFirst();
                setStandingTestScore(league, round, own, goals, 0);
                return fixture;
        }

        @Test
        void leagueAndBallonOrUseOfficialCoverageDatesAndKeepRecordedWinners() {
                String email = "career-awards@test.fr";
                long season = createSeason("career-awards");
                long club = clubs.findByOwner_Email(email).orElseThrow().getId();
                long rival = createTeam(season, "FC Valmont", false);
                long own = createTeam(season, "Coach FC", true);
                long league = createCompetition(season);
                long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe nationale");
                LocalDate first = SEASON_START;
                LocalDate second = first.plusWeeks(1);
                LocalDate lastLeague = first.plusWeeks(3);
                LocalDate finalDate = first.plusWeeks(8);
                insertFixture(season, league, 1, first, own, rival);
                insertFixture(season, league, 2, second, own, rival);
                insertFixture(season, league, 3, lastLeague, own, rival);
                calendar.insertNationalCupFixture(season, cup, 3, 1, finalDate, own, rival);

                recordCoveredFixture(season, league, 1, own, 0, 0, 0, 0, 0);
                assertEquals(0L, awardCount(season));
                var ranking = careerAwards.rankings(season, league, first, first.plusDays(1),
                                null, null, false, 1, 60, false);
                assertEquals(List.of("Gardien adverse", "Défenseur adverse", "Défenseur du club"),
                                ranking.stream().map(CareerAwardRepository.Candidate::name).toList());
                assertEquals(ranking.get(1).points(), ranking.get(2).points());
                assertTrue(ranking.get(1).teamId() < ranking.get(2).teamId());
                recordCoveredFixture(season, league, 2, own, 1, 0, 1, 0, 0);
                assertEquals(1L, awardCount(season));
                assertAward(season, "month", first.withDayOfMonth(1), own, "Défenseur du club", second, 17);
                assertFalse(calendar.isSeasonCompleted(season));

                recordCoveredFixture(season, league, 3, own, 0, 3, 0, 3, 0);
                assertEquals(4L, awardCount(season));
                assertAward(season, "month", lastLeague.withDayOfMonth(1), rival, "Buteur adverse", lastLeague, 14);
                assertAward(season, "player-of-season", first, own, "Défenseur du club", lastLeague, 17);
                assertAward(season, "top-scorer", first, rival, "Buteur adverse", lastLeague, 15);
                var news = clubNews.findLatest(club, 30);
                assertTrue(news.stream().anyMatch(a -> a.category() == ClubNewsRepository.Category.PERFORMANCE
                                && a.title().contains("Buteur adverse") && a.date().equals(lastLeague)));
                assertTrue(news.stream().anyMatch(a -> a.category() == ClubNewsRepository.Category.TROPHY
                                && a.title().contains("FC Valmont") && a.date().equals(lastLeague)));

                recordCoveredFixture(season, cup, 3, own, 0, 4, 0, 0, 4);
                assertEquals(4L, awardCount(season));
                assertTrue(calendar.isSeasonCompleted(season));
                assertTrue(clubNews.findLatest(club, 30).stream().anyMatch(a ->
                                a.category() == ClubNewsRepository.Category.TROPHY
                                        && a.title().contains("coupe nationale") && a.date().equals(finalDate)));

                LocalDate nextStart = first.plusYears(1);
                seasonService.startNextSeason(email);
                assertEquals(5L, awardCount(season));
                assertAward(season, "ballon-or", first, rival, "Défenseur adverse", nextStart, 68);
                var ballon = clubNews.findLatest(club, 30).getFirst();
                assertEquals(nextStart, ballon.date());
                assertTrue(ballon.title().contains("Ballon d’Or de Coach"));
                assertTrue(ballon.description().contains("Podium"));
                assertEquals("PILOT", ballon.ballonOr().scope());
                assertNull(ballon.ballonOr().snapshot());
                assertEquals("Défenseur adverse", ballon.ballonOr().historicalWinner().name());
                assertEquals(68, ballon.ballonOr().historicalWinner().points());
                jdbc.update("""
                                UPDATE career_match_performances SET goals = 20
                                WHERE team_id = ? AND player_number = 1
                                """, own);
                competitionJournal.publishBallonOr(club, season, first, nextStart);
                assertEquals(5L, awardCount(season));
                assertAward(season, "ballon-or", first, rival, "Défenseur adverse", nextStart, 68);
                assertEquals(ballon, clubNews.findLatest(club, 30).getFirst());
                assertTrue(clubHistory.findHistoricalScorers(club).isEmpty());
        }

        @Test
        void publishesRivalScoringStreakAtFiveMatchesAndKeepsCareersIsolated() {
                long firstSeason = createSeason("rival-run");
                long firstClub = clubs.findByOwner_Email("rival-run@test.fr").orElseThrow().getId();
                long firstLeague = createCompetition(firstSeason);
                long own = createTeam(firstSeason, "Coach FC", true);
                long rival = createTeam(firstSeason, "FC Valmont", false);
                for (int round = 1; round <= 6; round++) {
                        insertFixture(firstSeason, firstLeague, round, SEASON_START.plusWeeks(round - 1L), own, rival);
                }

                long otherSeason = createSeason("rival-run-other");
                long otherClub = clubs.findByOwner_Email("rival-run-other@test.fr").orElseThrow().getId();
                long otherLeague = createCompetition(otherSeason);
                long otherOwn = createTeam(otherSeason, "Coach FC", true);
                long otherRival = createTeam(otherSeason, "FC Valmont", false);
                insertFixture(otherSeason, otherLeague, 1, SEASON_START, otherOwn, otherRival);
                recordCoveredFixture(otherSeason, otherLeague, 1, otherOwn, 0, 1, 0, 1, 0);

                for (int round = 1; round <= 4; round++) {
                        recordCoveredFixture(firstSeason, firstLeague, round, own, 0, 1, 0, 1, 0);
                }
                assertTrue(clubNews.findLatest(firstClub, 30).stream().noneMatch(a -> a.title().contains("enchaîne les buts")));
                recordCoveredFixture(firstSeason, firstLeague, 5, own, 0, 1, 0, 1, 0);
                recordCoveredFixture(firstSeason, firstLeague, 6, own, 0, 1, 0, 1, 0);
                var series = clubNews.findLatest(firstClub, 30).stream()
                                .filter(a -> a.title().contains("enchaîne les buts")).toList();
                assertEquals(1, series.size());
                assertEquals(SEASON_START.plusWeeks(4), series.getFirst().date());
                assertTrue(series.getFirst().description().contains("5 rencontres consécutives"));
                assertTrue(clubNews.findLatest(otherClub, 30).stream().noneMatch(a -> a.title().contains("enchaîne les buts")));
                assertTrue(clubHistory.findHistoricalScorers(firstClub).isEmpty());
        }

        private void recordCoveredFixture(long season, long competition, int round, long own,
                        int scored, int conceded, int ownDefender, int rivalScorer, int rivalDefender) {
                setStandingTestScore(competition, round, own, scored, conceded);
                var match = matchPerformances.findMatch(calendar.findRoundFixtureIds(season, competition, round)
                                .getFirst());
                var home = List.of(new CareerMatchPerformanceRepository.Performance(
                                1, "Défenseur du club", "DC", 90, ownDefender, null));
                var away = List.of(
                        new CareerMatchPerformanceRepository.Performance(
                                1, "Buteur adverse", "BU", 90, rivalScorer, null),
                        new CareerMatchPerformanceRepository.Performance(
                                2, "Défenseur adverse", "DC", 90, rivalDefender, null),
                        new CareerMatchPerformanceRepository.Performance(
                                3, "Gardien adverse", "G", 90, 0, null));
                assertTrue(matchPerformances.insert(match, "QUICK", home, away));
                competitionJournal.afterFixture(match, home, away);
                competitionJournal.afterLeagueRound(match);
        }

        private long awardCount(long season) {
                return jdbc.queryForObject("SELECT COUNT(*) FROM career_player_awards WHERE season_id = ?",
                                Long.class, season);
        }

        private void assertAward(long season, String type, LocalDate period, long team,
                        String winner, LocalDate date, long points) {
                var actual = jdbc.queryForMap("""
                                SELECT winner_team_id, winner_name, awarded_on::text AS awarded_on, points
                                FROM career_player_awards WHERE season_id = ? AND distinction = ? AND period_start = ?
                                """, season, type, period);
                assertEquals(team, actual.get("winner_team_id"));
                assertEquals(winner, actual.get("winner_name"));
                assertEquals(date.toString(), actual.get("awarded_on"));
                assertEquals(points, actual.get("points"));
        }

        private void assertRoundPerformances(long season, String code, int round, int expectedFixtures) {
                var recorded = jdbc.queryForList("""
                                SELECT f.id,
                                    f.home_goals, f.away_goals,
                                    SUM(p.goals) FILTER (WHERE p.team_id = f.home_team_id) AS home_attributed,
                                    SUM(p.goals) FILTER (WHERE p.team_id = f.away_team_id) AS away_attributed,
                                    COUNT(*) FILTER (WHERE p.team_id NOT IN (f.home_team_id, f.away_team_id)) AS wrong_team
                                FROM career_fixtures f
                                JOIN career_competitions c ON c.id = f.competition_id
                                JOIN career_match_coverage covered ON covered.fixture_id = f.id AND covered.complete
                                JOIN career_match_performances p ON p.fixture_id = f.id
                                WHERE f.season_id = ? AND c.code = ? AND f.round_no = ?
                                GROUP BY f.id
                                """, season, code, round);
                assertEquals(expectedFixtures, recorded.size());
                for (var fixture : recorded) {
                        assertEquals(((Number) fixture.get("home_goals")).longValue(), fixture.get("home_attributed"));
                        assertEquals(((Number) fixture.get("away_goals")).longValue(), fixture.get("away_attributed"));
                        assertEquals(0L, fixture.get("wrong_team"));
                }
        }

        @Test
        void countsNationalCupWonOnPenaltiesBeforeSeasonEnds() {

                long seasonId = createSeason("history-cup-title");

                long clubId = jdbc.queryForObject("""
                                SELECT club_id
                                FROM career_seasons
                                WHERE id = ?
                                """, Long.class, seasonId);

                long leagueId = createCompetition(seasonId);

                long playerTeam = createTeam(
                                seasonId, "Coach FC", true);

                long opponent = createTeam(
                                seasonId, "Adversaire", false);

                // Un match de championnat reste à jouer.

                insertFixture(
                                seasonId,
                                leagueId,
                                1,
                                SEASON_START,
                                playerTeam,
                                opponent);

                long cupId = calendar.insertCompetition(
                                seasonId,
                                "NATIONAL_CUP",
                                "Coupe nationale");

                // Le club du joueur dispute la finale à l'extérieur.

                calendar.insertNationalCupFixture(
                                seasonId,
                                cupId,
                                3,
                                1,
                                SEASON_START.plusWeeks(2),
                                opponent,
                                playerTeam);

                // Avant la finale, aucun trophée.

                assertEquals(
                                0L,
                                clubHistoryService.findTrophyCounts(clubId)
                                                .nationalCup());

                // Match nul 1-1, victoire du joueur 5-4 aux tirs au but.

                jdbc.update("""
                                UPDATE career_fixtures
                                SET home_goals = 1,
                                    away_goals = 1,
                                    home_penalties = 4,
                                    away_penalties = 5
                                WHERE competition_id = ?
                                  AND round_no = 3
                                  AND cup_slot = 1
                                """, cupId);

                assertFalse(calendar.isSeasonCompleted(seasonId));

                var trophies = clubHistoryService.findTrophyCounts(clubId);

                assertEquals(1L, trophies.nationalCup());
                assertEquals(0L, trophies.league());

                long finalId = calendar.findRoundFixtureIds(seasonId, cupId, 3).getFirst();
                clubNewsService.publishMatchResult("history-cup-title@test.fr", seasonId, finalId);
                clubNewsService.publishMatchResult("history-cup-title@test.fr", seasonId, finalId);
                var trophiesInNews = clubNews.findLatest(clubId, 10).stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.TROPHY)
                                .toList();
                assertEquals(1, trophiesInNews.size());
                assertTrue(trophiesInNews.getFirst().description().contains("premier trophée"));

                // Une deuxième lecture ne duplique pas le trophée.

                assertEquals(
                                trophies,
                                clubHistoryService.findTrophyCounts(clubId));

                // Les tirs au but ne sont pas ajoutés aux statistiques.

                var stats = clubHistory.findHistoryStats(clubId);

                assertEquals(0L, stats.wins());
                assertEquals(1L, stats.goalsFor());
                assertEquals(1L, stats.goalsAgainst());

                var titleSeasons = clubHistoryService.findTrophySeasons(clubId);

                assertEquals(1, titleSeasons.nationalCup().size());

                var title = titleSeasons.nationalCup().getFirst();

                assertEquals(seasonId, title.seasonId());
                assertEquals(SEASON_START, title.startsOn());

                assertTrue(titleSeasons.league().isEmpty());
        }

        @Test
        void returnsNoHistoricalTopScorerWithoutGoals() {

                long seasonId = createSeason("history-no-scorer");

                long clubId = jdbc.queryForObject("""
                                SELECT club_id
                                FROM career_seasons
                                WHERE id = ?
                                """, Long.class, seasonId);

                assertTrue(
                                clubHistory.findTopScorer(clubId).isEmpty());
        }

        @Test
        void aggregatesHistoricalScorerGoalsAcrossSeasons() {

                long firstSeason = createSeason("history-scorer");

                long clubId = jdbc.queryForObject("""
                                SELECT club_id
                                FROM career_seasons
                                WHERE id = ?
                                """, Long.class, firstSeason);

                long secondSeason = jdbc.queryForObject("""
                                INSERT INTO career_seasons (club_id, starts_on)
                                VALUES (?, ?)
                                RETURNING id
                                """,
                                Long.class,
                                clubId,
                                SEASON_START.plusYears(1));

                var firstPlayer = players.saveAndFlush(
                                new Player("Attaquant A", "BU", (short) 91));

                var secondPlayer = players.saveAndFlush(
                                new Player("Attaquant B", "BU", (short) 88));

                for (long seasonId : List.of(
                                firstSeason,
                                secondSeason)) {

                        long competitionId = createCompetition(seasonId);

                        long playerTeam = createTeam(
                                        seasonId, "Coach FC", true);

                        long opponent = createTeam(
                                        seasonId, "Adversaire", false);

                        long fixtureId = jdbc.queryForObject("""
                                        INSERT INTO career_fixtures (
                                            season_id,
                                            competition_id,
                                            round_no,
                                            scheduled_on,
                                            home_team_id,
                                            away_team_id,
                                            home_goals,
                                            away_goals
                                        )
                                        VALUES (?, ?, 1, ?, ?, ?, 3, 0)
                                        RETURNING id
                                        """,
                                        Long.class,
                                        seasonId,
                                        competitionId,
                                        SEASON_START,
                                        playerTeam,
                                        opponent);

                        playerMatchStats.saveGoals(
                                        fixtureId, firstPlayer.getId(), 2);

                        playerMatchStats.saveGoals(
                                        fixtureId, secondPlayer.getId(), 1);
                }

                var scorer = clubHistory.findTopScorer(clubId)
                                .orElseThrow();

                assertEquals(
                                firstPlayer.getId().longValue(),
                                scorer.player().id());

                assertEquals("Attaquant A", scorer.player().name());
                assertEquals("BU", scorer.player().position());
                assertEquals(91, scorer.player().overallRating());
                assertEquals("STAR", scorer.player().cardTier().name());

                assertEquals(4L, scorer.goals());

                // Le joueur reste dans l'historique même
                // lorsqu'il n'appartient pas à l'effectif actuel.

                assertFalse(
                                clubs.findSquadPlayerIds(clubId)
                                                .contains(firstPlayer.getId()));

                var ranking = clubHistory.findHistoricalScorers(clubId);

                assertEquals(2, ranking.size());

                assertEquals(
                                firstPlayer.getId().longValue(),
                                ranking.get(0).player().id());

                assertEquals(4L, ranking.get(0).goals());

                assertEquals(
                                secondPlayer.getId().longValue(),
                                ranking.get(1).player().id());

                assertEquals(2L, ranking.get(1).goals());
                assertEquals(List.of(ranking.get(1)), clubHistory.findHistoricalScorers(clubId,
                                List.of(secondPlayer.getId(), secondPlayer.getId())));
                assertTrue(clubHistory.findHistoricalScorers(clubId, List.of()).isEmpty());

                // Le premier du classement est bien
                // le meilleur buteur historique.

                assertEquals(scorer, ranking.getFirst());
        }

        @Test
        void excludesOtherClubsGoalsFromHistoricalTopScorer() {

                long ownSeason = createSeason("history-own-scorer");

                long otherSeason = createSeason("history-other-scorer");

                long clubId = jdbc.queryForObject("""
                                SELECT club_id
                                FROM career_seasons
                                WHERE id = ?
                                """, Long.class, ownSeason);

                var ownPlayer = players.saveAndFlush(
                                new Player("Mon attaquant", "BU", (short) 85));

                var otherPlayer = players.saveAndFlush(
                                new Player("Autre attaquant", "BU", (short) 95));

                for (long seasonId : List.of(
                                ownSeason,
                                otherSeason)) {

                        long competitionId = createCompetition(seasonId);

                        long playerTeam = createTeam(
                                        seasonId, "Club joueur", true);

                        long opponent = createTeam(
                                        seasonId, "Adversaire", false);

                        boolean ownCareer = seasonId == ownSeason;

                        int goals = ownCareer ? 2 : 5;

                        long fixtureId = jdbc.queryForObject("""
                                        INSERT INTO career_fixtures (
                                            season_id,
                                            competition_id,
                                            round_no,
                                            scheduled_on,
                                            home_team_id,
                                            away_team_id,
                                            home_goals,
                                            away_goals
                                        )
                                        VALUES (?, ?, 1, ?, ?, ?, ?, 0)
                                        RETURNING id
                                        """,
                                        Long.class,
                                        seasonId,
                                        competitionId,
                                        SEASON_START,
                                        playerTeam,
                                        opponent,
                                        goals);

                        playerMatchStats.saveGoals(
                                        fixtureId,
                                        ownCareer
                                                        ? ownPlayer.getId()
                                                        : otherPlayer.getId(),
                                        goals);
                }

                var scorer = clubHistory.findTopScorer(clubId)
                                .orElseThrow();

                assertEquals(
                                ownPlayer.getId().longValue(),
                                scorer.player().id());

                assertEquals(2L, scorer.goals());
                var ranking = clubHistory.findHistoricalScorers(clubId);

                assertEquals(1, ranking.size());

                assertEquals(
                                ownPlayer.getId().longValue(),
                                ranking.getFirst().player().id());

                assertEquals(2L, ranking.getFirst().goals());
        }

        @Test
        void exposesEmptyHistoryForNewClub() throws Exception {

                String email = "history-api-empty@test.fr";

                User owner = users.saveAndFlush(
                                new User(
                                                "history-api-empty",
                                                email,
                                                "hashedPassword"));

                clubs.saveAndFlush(
                                new Club(
                                                owner,
                                                "Coach FC",
                                                "Coach Arena",
                                                "Montpellier",
                                                "France"));

                mockMvc.perform(
                                get("/api/clubs/me/history")
                                                .with(user(email)))

                                .andExpect(status().isOk())

                                .andExpect(jsonPath("$.stats.seasons").value(0))
                                .andExpect(jsonPath("$.stats.wins").value(0))
                                .andExpect(jsonPath("$.stats.goalsFor").value(0))
                                .andExpect(jsonPath("$.stats.goalsAgainst").value(0))

                                .andExpect(jsonPath("$.trophies.league").value(0))
                                .andExpect(jsonPath("$.trophies.nationalCup").value(0))
                                .andExpect(jsonPath("$.trophies.championsLeague").value(0))
                                .andExpect(jsonPath("$.trophies.europaLeague").value(0))
                                .andExpect(jsonPath("$.trophySeasons.league").isEmpty())
                                .andExpect(jsonPath("$.trophySeasons.nationalCup").isEmpty())
                                .andExpect(jsonPath("$.trophySeasons.championsLeague").isEmpty())
                                .andExpect(jsonPath("$.trophySeasons.europaLeague").isEmpty())
                                .andExpect(jsonPath("$.topScorer")
                                                .value(org.hamcrest.Matchers.nullValue()));
        }

        @Test
        void exposesRealClubHistoryAndTopScorer() throws Exception {

                long seasonId = createSeason("history-api-results");

                long competitionId = createCompetition(seasonId);

                long playerTeam = createTeam(
                                seasonId, "Coach FC", true);

                long opponent = createTeam(
                                seasonId, "Adversaire", false);

                var scorer = players.saveAndFlush(
                                new Player("Attaquant historique", "BU", (short) 92));

                long fixtureId = jdbc.queryForObject("""
                                INSERT INTO career_fixtures (
                                    season_id,
                                    competition_id,
                                    round_no,
                                    scheduled_on,
                                    home_team_id,
                                    away_team_id,
                                    home_goals,
                                    away_goals
                                )
                                VALUES (?, ?, 1, ?, ?, ?, 3, 1)
                                RETURNING id
                                """,
                                Long.class,
                                seasonId,
                                competitionId,
                                SEASON_START,
                                playerTeam,
                                opponent);

                playerMatchStats.saveGoals(
                                fixtureId,
                                scorer.getId(),
                                3);

                mockMvc.perform(
                                get("/api/clubs/me/history")
                                                .with(user("history-api-results@test.fr")))

                                .andExpect(status().isOk())

                                .andExpect(jsonPath("$.stats.seasons").value(1))
                                .andExpect(jsonPath("$.stats.wins").value(1))
                                .andExpect(jsonPath("$.stats.goalsFor").value(3))
                                .andExpect(jsonPath("$.stats.goalsAgainst").value(1))

                                .andExpect(jsonPath("$.topScorer.player.name")
                                                .value("Attaquant historique"))

                                .andExpect(jsonPath("$.topScorer.player.position")
                                                .value("BU"))

                                .andExpect(jsonPath("$.topScorer.player.overallRating")
                                                .value(92))

                                .andExpect(jsonPath("$.topScorer.player.cardTier")
                                                .value("GOAT"))

                                .andExpect(jsonPath("$.topScorer.goals").value(3));
        }

        @Test
        void exposesOnlyTheAuthenticatedClubsHistory() throws Exception {

                long ownSeason = createSeason("history-api-own");
                long otherSeason = createSeason("history-api-other");

                for (long seasonId : List.of(ownSeason, otherSeason)) {

                        long competitionId = createCompetition(seasonId);

                        long playerTeam = createTeam(
                                        seasonId, "Club joueur", true);

                        long opponent = createTeam(
                                        seasonId, "Adversaire", false);

                        insertFixture(
                                        seasonId,
                                        competitionId,
                                        1,
                                        SEASON_START,
                                        playerTeam,
                                        opponent);

                        int goals = seasonId == ownSeason ? 2 : 8;

                        setStandingTestScore(
                                        competitionId,
                                        1,
                                        playerTeam,
                                        goals,
                                        0);
                }

                mockMvc.perform(
                                get("/api/clubs/me/history")
                                                .with(user("history-api-own@test.fr")))

                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.stats.seasons").value(1))
                                .andExpect(jsonPath("$.stats.wins").value(1))
                                .andExpect(jsonPath("$.stats.goalsFor").value(2));

                mockMvc.perform(
                                get("/api/clubs/me/history")
                                                .with(user("history-api-other@test.fr")))

                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.stats.seasons").value(1))
                                .andExpect(jsonPath("$.stats.goalsFor").value(8));
        }

        @Test
        void refusesUnauthenticatedHistoryAccess() throws Exception {

                mockMvc.perform(
                                get("/api/clubs/me/history"))

                                .andExpect(status().isForbidden());
        }

        @Test
        void returnsNotFoundWhenUserHasNoClub() throws Exception {

                String email = "history-api-no-club@test.fr";

                users.saveAndFlush(
                                new User(
                                                "history-api-no-club",
                                                email,
                                                "hashedPassword"));

                mockMvc.perform(
                                get("/api/clubs/me/history")
                                                .with(user(email)))

                                .andExpect(status().isNotFound());
        }

        @Test
        void exposesHistoricalScorersInStableRankingOrder()
                        throws Exception {

                long seasonId = createSeason("history-ranking");

                long competitionId = createCompetition(seasonId);

                long playerTeam = createTeam(
                                seasonId, "Coach FC", true);

                long opponent = createTeam(
                                seasonId, "Adversaire", false);

                var firstPlayer = players.saveAndFlush(
                                new Player("Attaquant Z", "BU", (short) 92));

                var secondPlayer = players.saveAndFlush(
                                new Player("Attaquant B", "BU", (short) 85));

                var thirdPlayer = players.saveAndFlush(
                                new Player("Attaquant A", "BU", (short) 88));

                long fixtureId = jdbc.queryForObject("""
                                INSERT INTO career_fixtures (
                                    season_id,
                                    competition_id,
                                    round_no,
                                    scheduled_on,
                                    home_team_id,
                                    away_team_id,
                                    home_goals,
                                    away_goals
                                )
                                VALUES (?, ?, 1, ?, ?, ?, 9, 0)
                                RETURNING id
                                """,
                                Long.class,
                                seasonId,
                                competitionId,
                                SEASON_START,
                                playerTeam,
                                opponent);

                playerMatchStats.saveGoals(
                                fixtureId, firstPlayer.getId(), 5);

                playerMatchStats.saveGoals(
                                fixtureId, secondPlayer.getId(), 2);

                playerMatchStats.saveGoals(
                                fixtureId, thirdPlayer.getId(), 2);

                mockMvc.perform(
                                get("/api/clubs/me/history/scorers")
                                                .with(user("history-ranking@test.fr")))

                                .andExpect(status().isOk())

                                .andExpect(jsonPath("$.length()").value(3))

                                .andExpect(jsonPath("$[0].player.name")
                                                .value("Attaquant Z"))

                                .andExpect(jsonPath("$[0].goals").value(5))

                                .andExpect(jsonPath("$[0].player.cardTier")
                                                .value("GOAT"))

                                .andExpect(jsonPath("$[1].player.name")
                                                .value("Attaquant A"))

                                .andExpect(jsonPath("$[1].goals").value(2))

                                .andExpect(jsonPath("$[2].player.name")
                                                .value("Attaquant B"))

                                .andExpect(jsonPath("$[2].goals").value(2));
        }

        @Test
        void exposesEmptyHistoricalScorersWithoutGoals()
                        throws Exception {

                createSeason("history-ranking-empty");

                mockMvc.perform(
                                get("/api/clubs/me/history/scorers")
                                                .with(user("history-ranking-empty@test.fr")))

                                .andExpect(status().isOk())

                                .andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        void refusesUnauthenticatedHistoricalScorersAccess()
                        throws Exception {

                mockMvc.perform(
                                get("/api/clubs/me/history/scorers"))

                                .andExpect(status().isForbidden());
                mockMvc.perform(get("/api/clubs/me/calendar/season/competitions/PILOT_LEAGUE/scorers"))
                                .andExpect(status().isForbidden());
        }

        private void assertPublishedMatchNews(
                        String email,
                        long matchId,
                        String resultJson) throws Exception {

                long clubId = clubs.findByOwner_Email(email)
                                .orElseThrow()
                                .getId();

                var articles = clubNews.findLatest(clubId, 100)
                                .stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.MATCH)
                                .toList();

                assertEquals(1, articles.size());

                var article = articles.getFirst();

                var result = json.readTree(resultJson);

                var expectedDate = jdbc.queryForObject("""
                                SELECT scheduled_on
                                FROM career_fixtures
                                WHERE id = ?
                                """,
                                (row, index) -> row.getObject(1, LocalDate.class),
                                matchId);

                assertEquals(expectedDate, article.date());

                assertNotNull(article.score());

                assertEquals(
                                result.path("homeGoals").asInt(),
                                article.score().homeGoals());

                assertEquals(
                                result.path("awayGoals").asInt(),
                                article.score().awayGoals());

                assertFalse(article.title().isBlank());

                assertFalse(article.description().isBlank());

                Long eventCount = jdbc.queryForObject("""
                                SELECT COUNT(*)
                                FROM club_news
                                WHERE club_id = ?
                                  AND event_key = ?
                                """,
                                Long.class,
                                clubId,
                                "match:" + matchId + ":result");

                assertEquals(1L, eventCount.longValue());
        }

        @Test
        void publishesIndividualPerformancesWithoutDuplicates() {

                String key = "news-performances";
                String email = key + "@test.fr";

                long seasonId = createSeason(key);

                long competitionId = createCompetition(seasonId);

                long playerTeam = createTeam(
                                seasonId, "Coach FC", true);

                long opponent = createTeam(
                                seasonId, "Union Nord", false);

                var firstPlayer = players.saveAndFlush(
                                new Player("Attaquant A", "BU", (short) 92));

                var secondPlayer = players.saveAndFlush(
                                new Player("Attaquant B", "AD", (short) 87));

                var thirdPlayer = players.saveAndFlush(
                                new Player("Attaquant C", "AG", (short) 82));

                long fixtureId = jdbc.queryForObject("""
                                INSERT INTO career_fixtures (
                                    season_id,
                                    competition_id,
                                    round_no,
                                    scheduled_on,
                                    home_team_id,
                                    away_team_id,
                                    home_goals,
                                    away_goals
                                )
                                VALUES (?, ?, 1, ?, ?, ?, 6, 0)
                                RETURNING id
                                """,
                                Long.class,
                                seasonId,
                                competitionId,
                                SEASON_START,
                                playerTeam,
                                opponent);

                playerMatchStats.saveGoals(
                                fixtureId, firstPlayer.getId(), 3);

                playerMatchStats.saveGoals(
                                fixtureId, secondPlayer.getId(), 2);

                playerMatchStats.saveGoals(
                                fixtureId, thirdPlayer.getId(), 1);

                // Publier les actualités.

                clubNewsService.publishMatchResult(
                                email, seasonId, fixtureId);

                // Simuler une répétition de la publication.

                clubNewsService.publishMatchResult(
                                email, seasonId, fixtureId);

                long clubId = clubs.findByOwner_Email(email)
                                .orElseThrow()
                                .getId();

                var articles = clubNews.findLatest(clubId, 10);

                assertEquals(7, articles.size());
                assertEquals(3L, articles.stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.RECORD)
                                .filter(article -> article.title().startsWith("Premier but recensé de "))
                                .filter(article -> article.description().contains("premier but recensé"))
                                .count());
                assertEquals(1L, articles.stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.AWARD)
                                .count());

                var performances = articles.stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.PERFORMANCE)
                                .toList();

                assertEquals(2, performances.size());

                assertTrue(performances.stream()
                                .anyMatch(article -> article.title().contains("Attaquant A")));

                assertTrue(performances.stream()
                                .anyMatch(article -> article.title().contains("Attaquant B")));

                assertFalse(performances.stream()
                                .anyMatch(article -> article.title().contains("Attaquant C")));

                assertEquals(1L, articles.stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.MATCH)
                                .count());
        }

        @Test
        void publishesHistoricalRecordsAndWinningStreaks() {

                String key = "news-records";
                String email = key + "@test.fr";

                long seasonId = createSeason(key);

                long competitionId = createCompetition(seasonId);

                long playerTeam = createTeam(
                                seasonId, "Coach FC", true);

                long opponent = createTeam(
                                seasonId, "Union Nord", false);

                long clubId = clubs.findByOwner_Email(email)
                                .orElseThrow()
                                .getId();

                // Simuler un historique de 49 buts
                // antérieur à la création des actualités.

                for (int round = 1; round <= 7; round++) {

                        insertFixture(
                                        seasonId,
                                        competitionId,
                                        round,
                                        SEASON_START.plusWeeks(round - 1),
                                        playerTeam,
                                        opponent);

                        setStandingTestScore(
                                        competitionId,
                                        round,
                                        playerTeam,
                                        7,
                                        7);
                }

                assertTrue(
                                clubNews.findLatest(clubId, 20).isEmpty());

                // Enregistrer quatre nouvelles victoires.

                for (int round = 8; round <= 11; round++) {

                        long fixtureId = jdbc.queryForObject("""
                                        INSERT INTO career_fixtures (
                                            season_id,
                                            competition_id,
                                            round_no,
                                            scheduled_on,
                                            home_team_id,
                                            away_team_id,
                                            home_goals,
                                            away_goals
                                        )
                                        VALUES (?, ?, ?, ?, ?, ?, 1, 0)
                                        RETURNING id
                                        """,
                                        Long.class,
                                        seasonId,
                                        competitionId,
                                        round,
                                        SEASON_START.plusWeeks(round - 1),
                                        playerTeam,
                                        opponent);

                        clubNewsService.publishMatchResult(
                                        email, seasonId, fixtureId);

                        // Une répétition ne doit pas créer
                        // de nouvel article.

                        clubNewsService.publishMatchResult(
                                        email, seasonId, fixtureId);
                }

                var articles = clubNews.findLatest(clubId, 20);

                // Quatre articles de résultats.

                assertEquals(4L, articles.stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.MATCH)
                                .count());

                // Trois records : 50 buts, trois victoires de suite et quatre cages inviolées.

                var records = articles.stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.RECORD)
                                .toList();

                assertEquals(3, records.size());
                assertTrue(records.stream().anyMatch(article -> article.title().equals("4 matchs sans encaisser")));

                assertTrue(records.stream()
                                .anyMatch(article -> article.description().contains("50 buts")));

                assertTrue(records.stream()
                                .anyMatch(article -> article.description().contains(
                                                "3 victoires consécutives")));

                assertEquals(8, articles.size());
                assertEquals(1L, articles.stream()
                                .filter(article -> article.category() == ClubNewsRepository.Category.FUN)
                                .count());
        }
}
