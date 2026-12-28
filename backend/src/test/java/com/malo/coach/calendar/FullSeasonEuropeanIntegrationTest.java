package com.malo.coach.calendar;

import com.malo.coach.support.IsolatedPostgres;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.EuropeanChoice;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"coach.catalog.import.enabled=false", "coach.catalog.organizations-import.enabled=false",
        "coach.champions-league.enabled=true", "coach.europa-league.enabled=true"})
@AutoConfigureMockMvc
@IsolatedPostgres
class FullSeasonEuropeanIntegrationTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entities;
    @Autowired private TransactionTemplate transactions;
    @Autowired private FullSeasonParticipants participants;
    @Autowired private UserRepository users;
    @Autowired private ClubRepository clubs;
    @Autowired private CareerCalendarRepository calendar;
    @Autowired private CareerOpponentRosterService snapshots;
    @Autowired private NationalCupRoundService cup;
    @Autowired private ChampionsLeagueCalendarService european;
    @Autowired private ChampionsLeagueCalendarRepository store;
    @Autowired private SportingSeasonProgressService progress;
    @Autowired private CareerSeasonService seasons;
    @Autowired private CareerSeasonReportService reports;
    @Autowired private CareerMatchSimulationService simulation;
    @Autowired private LiveMatchSessionService live;
    @Autowired private ObjectMapper json;
    @Autowired private MockMvc api;
    @MockitoSpyBean private MatchScoreSimulator simulator;

    @BeforeAll
    static void prepareCatalog(@Autowired TransactionTemplate transactions, @Autowired JdbcTemplate jdbc) {
        transactions.executeWithoutResult(status -> insertCatalog(jdbc));
    }

    private static void insertCatalog(JdbcTemplate jdbc) {
        var ranks = InitialEuropeanRankings.load();
        var divisions = List.of(
                new Division("France", "api-football", "61", "1298", 18),
                new Division("Angleterre", "wikidata", "Q9448", "1346", 20),
                new Division("Allemagne", "wikidata", "Q82595", "185", 18),
                new Division("Italy", "api-football", "135", "512", 20),
                new Division("Espagne", "wikidata", "Q324867", "535", 20));
        for (var division : divisions) {
            long league = jdbc.queryForObject("""
                    INSERT INTO leagues (name, country, division_level, source, source_league_id)
                    VALUES (?, ?, 1, ?, ?) RETURNING id
                    """, Long.class, "Division " + division.country(), division.country(), division.source(), division.sourceId());
            var historical = ranks.get(new InitialEuropeanRankings.Key(division.source(), division.sourceId()));
            for (int i = 0; i < division.size(); i++) {
                var key = switch (i) {
                    case 0 -> new InitialEuropeanRankings.Key("api-football", division.removedId());
                    default -> i <= historical.size() ? historical.get(i - 1)
                            : new InitialEuropeanRankings.Key("api-football", "fixture-" + league + "-" + i);
                };
                long real = jdbc.queryForObject("""
                        INSERT INTO real_clubs (name, league_id, source, source_club_id)
                        VALUES (?, ?, ?, ?) RETURNING id
                        """, Long.class, "Club " + division.country() + " " + i, league, key.source(), key.id());
                jdbc.update("""
                        INSERT INTO players (name, position, overall_rating, real_club_id)
                        SELECT 'Joueur ' || number, CASE WHEN number = 1 THEN 'G' ELSE 'DC' END, 70, ?
                        FROM generate_series(1, 11) AS player(number)
                        """, real);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"France,18,CHAMPIONS_LEAGUE,true", "Angleterre,20,EUROPA_LEAGUE,false",
            "France,18,NONE,false", "Angleterre,20,CHAMPIONS_LEAGUE,false"})
    @Transactional
    void playsBothEditionsOnTheReservedDates(String country, int teams, EuropeanChoice choice, boolean finalist)
            throws Exception {
        var fixture = createViaApi(country, teams, choice, finalist ? "finaliste" : choice.name());
        long c1 = store.findActiveCompetition(fixture.season(), ChampionsLeagueCalendarRepository.CODE).orElseThrow();
        long c3 = store.findActiveCompetition(fixture.season(), ChampionsLeagueCalendarRepository.EUROPA).orElseThrow();
        var c1Initial = store.load(c1);
        var c3Initial = store.load(c3);
        assertEquals(72, c1Initial.fixtures().size());
        assertEquals(16, c3Initial.fixtures().size());
        assertEquals(24, c1Initial.participants().size());
        assertEquals(16, c3Initial.participants().size());
        var ids = Stream.concat(c1Initial.participants().stream(), c3Initial.participants().stream())
                .map(ChampionsLeagueCalendarRepository.Participant::realClubId).toList();
        assertEquals(40, ids.stream().distinct().count());
        assertFalse(ids.contains(fixture.removed()));
        assertEquals(choice == EuropeanChoice.CHAMPIONS_LEAGUE,
                c1Initial.participants().stream().anyMatch(p -> p.realClubId() == null));
        assertEquals(choice == EuropeanChoice.EUROPA_LEAGUE,
                c3Initial.participants().stream().anyMatch(p -> p.realClubId() == null));
        assertEquals(ChampionsLeagueCalendarService.reservedMatchdays(fixture.plan(), CHAMPIONS_LEAGUE), c1Initial.matchdays());
        assertEquals(ChampionsLeagueCalendarService.reservedMatchdays(fixture.plan(), EUROPA_LEAGUE), c3Initial.matchdays());

        long unplayed = officialCount(fixture.season());
        assertTrue(seasons.findNextMatch(fixture.email()).isPresent());
        assertTrue(seasons.findChampionsLeague(fixture.email(), fixture.season()).isPresent());
        assertTrue(seasons.findEuropaLeague(fixture.email(), fixture.season()).isPresent());
        assertEquals(unplayed, officialCount(fixture.season()));
        assertFalse(calendar.isSeasonCompleted(fixture.season()));
        runSeason(fixture, choice, finalist, choice != EuropeanChoice.CHAMPIONS_LEAGUE);

        var resultsC1 = store.matches(c1);
        var resultsC3 = store.matches(c3);
        assertEdition(fixture, resultsC1, CHAMPIONS_LEAGUE, 101);
        assertEdition(fixture, resultsC3, EUROPA_LEAGUE, 29);
        assertEquals(c1Initial.matchdays(), store.load(c1).matchdays());
        assertEquals(c3Initial.matchdays(), store.load(c3).matchdays());
        assertEquals(LocalDate.of(2027, 5, 26), resultsC1.getLast().date());
        assertEquals(LocalDate.of(2027, 5, 20), resultsC3.getLast().date());
        assertFalse(isPlayerFinal(fixture, resultsC3.getLast()));
        assertEquals(finalist, isPlayerFinal(fixture, resultsC1.getLast()));
        assertPersistedRest(fixture);

        european.prepareFullSeason(fixture.email(), fixture.season(), fixture.plan(), new Random(99));
        assertEquals(SportingSeasonProgressService.State.FINISHED, progress.advance(fixture.email(), fixture.season()).state());
        assertEquals(resultsC1, store.matches(c1));
        assertEquals(resultsC3, store.matches(c3));
        boolean nationalFinalist = choice != EuropeanChoice.CHAMPIONS_LEAGUE;
        assertEquals(finalist || nationalFinalist ? 1 : 0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM club_economy_transactions WHERE club_id = ? AND source_type = 'COMPETITION_TITLE'
                """, Integer.class, fixture.club()));
        if (choice == EuropeanChoice.NONE || choice == EuropeanChoice.EUROPA_LEAGUE) {
            long next = transitionViaApi(fixture);
            assertEquals(calendar.findSeasonForClub(fixture.club(), fixture.season()).orElseThrow().format(),
                    calendar.findSeasonForClub(fixture.club(), next).orElseThrow().format());
            assertEquals(fixture.plan().startsOn().getYear() + 1,
                    calendar.findSeasonForClub(fixture.club(), next).orElseThrow().startsOn().getYear());
            assertEquals(calendar.findRealOpponentIds(fixture.season()), calendar.findRealOpponentIds(next));
            assertEquals(resultsC1, store.matches(c1));
            assertEquals(resultsC3, store.matches(c3));
        }
    }

    @ParameterizedTest
    @CsvSource({"Allemagne,18", "Italie,20", "Espagne,20"})
    @Transactional
    void createsTheOtherCompleteLeaguesThroughTheApi(String country, int teams) throws Exception {
        var fixture = createViaApi(country, teams, EuropeanChoice.NONE, "creation");
        assertEquals(teams * (teams - 1), calendar.findLeagueMatches(fixture.season()).size());
        assertEquals(teams - 16, calendar.findNationalCupMatches(fixture.season()).size());
        assertTrue(calendar.findNationalCupMatches(fixture.season()).stream()
                .anyMatch(match -> match.playerAtHome() || match.playerAtAway()));
        assertEquals(0, officialCount(fixture.season()));
    }

    private Fixture createViaApi(String country, int teams, EuropeanChoice choice, String scenario) throws Exception {
        var selection = participants.select(country);
        String email = "coach-api-" + country + "-" + scenario + "@example.test";
        long owner = createClub(country, choice, scenario, email, selection.domesticOpponents().getFirst());
        String endpoint = "/api/clubs/me/calendar/season";
        long started = System.nanoTime();
        var creation = api.perform(post(endpoint).with(user(email)).with(csrf())).andReturn();
        assertEquals(201, creation.getResponse().getStatus(), () -> {
            var failure = creation.getResolvedException();
            return failure == null ? creation.getResponse().getErrorMessage()
                    : failure + " (" + failure.getCause() + ")";
        });
        System.out.printf("SEASON-07B création API (transaction de test active=%s) : %.1f ms%n",
                TransactionSynchronizationManager.isActualTransactionActive(), (System.nanoTime() - started) / 1_000_000.0);
        var season = calendar.findLatestSeason(owner).orElseThrow();
        var plan = new SeasonCalendarPlanner().plan(2026, teams);
        assertEquals(SportingSeasonFormat.forPlan(plan), season.format());
        assertEquals(plan.startsOn(), season.startsOn());
        assertEquals(selection.domesticOpponents(), calendar.findRealOpponentIds(season.id()));
        api.perform(post(endpoint).with(user(email)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.seasonId").value(season.id()));
        long league = jdbc.queryForObject("SELECT id FROM career_competitions WHERE season_id = ? AND code = 'PILOT_LEAGUE'",
                Long.class, season.id());
        long player = calendar.findPilotLeagueStandings(season.id()).stream()
                .filter(CareerLeagueStanding::playerControlled).findFirst().orElseThrow().teamId();
        return new Fixture(email, owner, season.id(), league, player, selection.replacedRealClubId(), plan);
    }

    private long createClub(String country, EuropeanChoice choice, String scenario, String email, long roster) {
        var user = users.saveAndFlush(new User("Coach " + country + " " + scenario, email, "hash"));
        long owner = clubs.saveAndFlush(new Club(user, "Coach Europe", "Stade", "Ville", country)).getId();
        jdbc.update("UPDATE clubs SET european_choice = ? WHERE id = ?", choice.name(), owner);
        jdbc.update("INSERT INTO club_players (club_id, player_id) SELECT ?, id FROM players WHERE real_club_id = ?",
                owner, roster);
        entities.clear();
        return owner;
    }

    private long transitionViaApi(Fixture fixture) throws Exception {
        String endpoint = "/api/clubs/me/calendar/season/next";
        long started = System.nanoTime();
        api.perform(post(endpoint).with(user(fixture.email())).with(csrf())).andExpect(status().isCreated());
        System.out.printf("SEASON-07B transition API (transaction de test ouverte) : %.1f ms%n",
                (System.nanoTime() - started) / 1_000_000.0);
        api.perform(post(endpoint).with(user(fixture.email())).with(csrf())).andExpect(status().isConflict());
        return calendar.findLatestSeason(fixture.club()).orElseThrow().id();
    }

    @ParameterizedTest
    @CsvSource({"1,true,CHAMPIONS_LEAGUE", "5,true,EUROPA_LEAGUE", "8,false,NONE"})
    @Transactional
    void adoptsTheCompleteFormatUsingUnfilteredLegacyRights(int place, boolean real, EuropeanChoice expected)
            throws Exception {
        var selection = participants.select("France");
        var fixture = seedLegacySeason("coach-transition-" + place + "@example.test", place, real);
        long season = fixture.season();
        var oldMatches = calendar.findLeagueMatches(season);
        assertTrue(calendar.isSeasonCompleted(season));
        assertEquals(place, calendar.findPilotLeagueStandings(season).stream()
                .filter(CareerLeagueStanding::playerControlled).findFirst().orElseThrow().position());
        long next = transitionViaApi(fixture);
        assertEquals(SportingSeasonFormat.FULL_18, calendar.findLatestSeason(fixture.club()).orElseThrow().format());
        assertEquals(oldMatches, calendar.findLeagueMatches(season));
        assertTrue(calendar.findNationalCupMatches(season).isEmpty());
        assertFalse(calendar.findRealOpponentIds(next).contains(selection.replacedRealClubId()));
        for (var code : List.of(ChampionsLeagueCalendarRepository.CODE, ChampionsLeagueCalendarRepository.EUROPA)) {
            var edition = store.load(store.findActiveCompetition(next, code).orElseThrow());
            assertFalse(edition.participants().stream().anyMatch(team -> Long.valueOf(selection.replacedRealClubId())
                    .equals(team.realClubId())));
            assertEquals(expected.name().equals(code), edition.participants().stream()
                    .anyMatch(team -> team.realClubId() == null));
        }
        if (!real) {
            var completePlan = new SeasonCalendarPlanner().plan(2027, 18);
            long player = calendar.findPilotLeagueStandings(next).stream()
                    .filter(CareerLeagueStanding::playerControlled).findFirst().orElseThrow().teamId();
            var adopted = new Fixture(fixture.email(), fixture.club(), next, 0, player, fixture.removed(), completePlan);
            runSeason(adopted, expected, false, false);
            assertEquals(0, foreignMatchCount(adopted));
            transitionViaApi(adopted);
            assertEquals(SportingSeasonFormat.FULL_18, calendar.findLatestSeason(fixture.club()).orElseThrow().format());
            assertTrue(foreignMatchCount(adopted) > 0);
        }
    }

    private Fixture seedLegacySeason(String email, int place, boolean real) {
        var selection = participants.select("France");
        long owner = createClub("France", EuropeanChoice.NONE, email.substring(0, email.indexOf('@')), email,
                selection.domesticOpponents().getFirst());
        var plan = new SeasonCalendarPlanner().plan(2026, 18);
        long season = calendar.insertSeason(owner, plan.startsOn());
        long league = calendar.insertCompetition(season, "PILOT_LEAGUE", "Championnat historique");
        long player = calendar.insertTeam(season, "Coach Europe", true);
        var table = new ArrayList<Long>();
        if (real) {
            var oldOpponents = new ArrayList<>(selection.domesticOpponents().subList(0, 6));
            oldOpponents.addFirst(selection.replacedRealClubId());
            table.addAll(snapshots.createTeams(season, oldOpponents));
        } else {
            PilotOpponentCatalog.names().forEach(name -> table.add(calendar.insertTeam(season, name, false)));
        }
        table.add(place - 1, player);
        calendar.insertFixtures(season, league, plan.startsOn(), new LeagueScheduleGenerator().generate(table));
        for (var fixture : new LeagueScheduleGenerator().generate(table)) {
            boolean homeWins = table.indexOf(fixture.homeTeamId()) < table.indexOf(fixture.awayTeamId());
            jdbc.update("""
                    UPDATE career_fixtures SET home_goals = ?, away_goals = ?
                    WHERE competition_id = ? AND home_team_id = ? AND away_team_id = ?
                    """, homeWins ? 2 : 0, homeWins ? 0 : 2, league, fixture.homeTeamId(), fixture.awayTeamId());
        }
        return new Fixture(email, owner, season, league, player, selection.replacedRealClubId(), plan);
    }

    @Test
    void concurrentAwardPreparationPersistsOneCompleteEditionAndSurvivesTransition() throws Exception {
        var watchdog = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory());
        var testThread = Thread.currentThread();
        long started = System.nanoTime();
        try {
            watchdog.scheduleWithFixedDelay(() -> reportSlowAward(testThread), 30, 30, TimeUnit.SECONDS);
            checkpoint(started, "création");
            var fixture = createViaApi("France", 18, EuropeanChoice.NONE, "award-race");
            checkpoint(started, "simulation");
            runSeason(fixture, EuropeanChoice.NONE, false, false);
            assertEquals(0, foreignMatchCount(fixture));
            checkpoint(started, "préparations concurrentes");
            verifyConcurrentAward(fixture);
            assertEquals(1446, foreignMatchCount(fixture));
            checkpoint(started, "statistiques avant transition");
            var stats = foreignStatistics(fixture);
            assertEquals(1446, stats.size());
            checkpoint(started, "transition");
            seasons.startNextSeason(fixture.email());
            checkpoint(started, "statistiques après transition");
            assertEquals(stats, foreignStatistics(fixture));
            assertEquals(1, jdbc.queryForObject("""
                    SELECT count(*) FROM career_player_awards WHERE season_id = ? AND ballon_or_snapshot IS NOT NULL
                    """, Integer.class, fixture.season()));
            checkpoint(started, "vérifications terminées");
        } finally {
            watchdog.shutdownNow();
        }
    }

    private static void checkpoint(long started, String phase) {
        System.out.printf("SEASON-07B award +%d ms — %s%n",
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), phase);
    }

    private void reportSlowAward(Thread testThread) {
        Thread.getAllStackTraces().forEach((thread, frames) -> {
            if (thread == testThread || thread.getName().startsWith("season-worker-")) {
                System.out.printf("SEASON-07B thread=%d state=%s%n", thread.threadId(), thread.getState());
                Stream.of(frames).filter(frame -> frame.getClassName().startsWith("com.malo.coach.")
                        || frame.getClassName().startsWith("org.postgresql."))
                        .limit(10).forEach(frame -> System.out.println("  " + frame));
            }
        });
        // Never log SQL text, parameter values, connection details or exception messages.
        try {
            var activity = jdbc.queryForList("""
                    SELECT pid, query_id, wait_event_type, wait_event, pg_blocking_pids(pid)::text AS blockers,
                           clock_timestamp() - query_start AS duration,
                           CASE WHEN query LIKE '%jsonb_agg(to_jsonb(p)%' THEN 'foreignStatistics'
                                WHEN query ILIKE '%career_match_performances%' THEN 'performances'
                                WHEN query ILIKE '%for update%' THEN 'row lock'
                                ELSE 'other' END AS operation
                    FROM pg_stat_activity
                    WHERE datname = current_database() AND pid <> pg_backend_pid() AND state = 'active'
                    """);
            System.out.println("SEASON-07B PostgreSQL " + activity);
        } catch (org.springframework.dao.DataAccessException failure) {
            System.out.println("SEASON-07B diagnostic indisponible " + failure.getClass().getSimpleName());
        }
    }

    private void verifyConcurrentAward(Fixture fixture) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<BallonOrCompetitionPaths.View> prepare = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start signal missing");
            return seasons.prepareSeasonAward(fixture.email(), fixture.season());
        };
        try (var workers = new SeasonWorkers()) {
            var first = workers.submit(prepare);
            var second = workers.submit(prepare);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            var award = first.get(60, TimeUnit.SECONDS);
            assertEquals("AVAILABLE", award.status());
            assertEquals(award, second.get(60, TimeUnit.SECONDS));
            assertEquals(award, seasons.prepareSeasonAward(fixture.email(), fixture.season()));
        }
    }

    private List<Map<String, Object>> foreignStatistics(Fixture fixture) {
        // Earlier rolled-back seasons can leave estimates near zero until the next auto-analyze.
        // Both workers (or the transition) must have committed before refreshing the test database.
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            assertTrue(connection.getAutoCommit());
            try (var statement = connection.createStatement()) {
                statement.execute("ANALYZE career_fixtures, career_match_coverage, career_match_performances");
            }
            return null;
        });
        return jdbc.queryForList("""
                SELECT f.id, f.home_goals, f.away_goals,
                       jsonb_agg(to_jsonb(p) ORDER BY p.team_id, p.player_number)::text AS performances
                FROM career_fixtures f JOIN career_match_coverage cv ON cv.fixture_id = f.id
                JOIN career_match_performances p ON p.fixture_id = f.id
                WHERE f.season_id = ? AND f.foreign_fixture AND cv.complete AND cv.source = 'FOREIGN'
                GROUP BY f.id HAVING count(*) = 22 AND sum(p.goals) = f.home_goals + f.away_goals
                ORDER BY f.id
                """, fixture.season());
    }

    @Test
    void serializesActualApiCreationAndTransition() throws Exception {
        String email = "coach-concurrence-api@example.test";
        long owner = transactions.execute(status -> createClub("France", EuropeanChoice.NONE, "concurrence", email,
                participants.select("France").domesticOpponents().getFirst()));
        assertEquals(List.of(200, 201), concurrentPosts(email, "/api/clubs/me/calendar/season"));
        assertEquals(1, countSeasons(owner));

        var legacy = transactions.execute(status -> seedLegacySeason("coach-double-transition@example.test", 8, false));
        assertEquals(List.of(201, 409), concurrentPosts(legacy.email(), "/api/clubs/me/calendar/season/next"));
        // The successful response body was discarded. A client retry cannot create a third season.
        api.perform(post("/api/clubs/me/calendar/season/next").with(user(legacy.email())).with(csrf()))
                .andExpect(status().isConflict());
        assertEquals(2, countSeasons(legacy.club()));
    }

    private int countSeasons(long owner) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM career_seasons WHERE club_id = ?", Integer.class, owner);
    }

    private List<Integer> concurrentPosts(String email, String endpoint) throws Exception {
        var start = new CountDownLatch(1);
        try (var threads = new SeasonWorkers()) {
            java.util.concurrent.Callable<Integer> command = () -> {
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Départ concurrent indisponible.");
                return api.perform(post(endpoint).with(user(email)).with(csrf())).andReturn().getResponse().getStatus();
            };
            var first = threads.submit(command);
            var second = threads.submit(command);
            start.countDown();
            return Stream.of(first.get(60, TimeUnit.SECONDS), second.get(60, TimeUnit.SECONDS)).sorted().toList();
        }
    }

    @Test
    @Transactional
    void rejectsProgressWithoutOwnershipOrCsrfAndRejectsAnInvalidCatalogue() throws Exception {
        var fixture = createViaApi("France", 18, EuropeanChoice.NONE, "securite");
        String endpoint = "/api/clubs/me/calendar/seasons/" + fixture.season() + "/progress";
        api.perform(get(endpoint)).andExpect(status().isForbidden());
        api.perform(get(endpoint).with(user("autre@example.test"))).andExpect(status().isNotFound());
        api.perform(post(endpoint).with(user(fixture.email())).param("competitionId", "1").param("round", "1"))
                .andExpect(status().isForbidden());
        api.perform(post(endpoint).with(user(fixture.email())).with(csrf())
                .param("competitionId", "1").param("round", "0")).andExpect(status().isBadRequest());
        assertEquals(0, officialCount(fixture.season()));

        var selection = participants.select("France");
        String email = "coach-invalid-catalogue@example.test";
        long owner = createClub("France", EuropeanChoice.NONE, "catalogue invalide", email,
                selection.domesticOpponents().getFirst());
        jdbc.update("UPDATE real_clubs SET source_club_id = 'reference-invalid' WHERE id = ?",
                selection.replacedRealClubId());
        api.perform(post("/api/clubs/me/calendar/season").with(user(email)).with(csrf()))
                .andExpect(status().isConflict());
        assertTrue(calendar.findLatestSeason(owner).isEmpty());
    }

    @Test
    @Transactional
    void preservesAPilotCareerWhenItsCompleteReferenceIsUnavailable() throws Exception {
        var legacy = seedLegacySeason("coach-pilote-sans-reference@example.test", 1, false);
        var oldMatches = calendar.findLeagueMatches(legacy.season());
        assertNull(reports.getReport(legacy.email(), legacy.season()).cup());
        jdbc.update("UPDATE real_clubs SET source_club_id = 'reference-invalid' WHERE id = ?", legacy.removed());
        long next = transitionViaApi(legacy);
        assertEquals(SportingSeasonFormat.LEGACY, calendar.findLatestSeason(legacy.club()).orElseThrow().format());
        assertEquals(56, calendar.findLeagueMatches(next).size());
        assertEquals(oldMatches, calendar.findLeagueMatches(legacy.season()));
        assertTrue(calendar.findNationalCupMatches(legacy.season()).isEmpty());
    }

    private void runSeason(Fixture fixture, EuropeanChoice choice, boolean finalist, boolean prepareAward) throws Exception {
        LocalDate previous = fixture.plan().startsOn();
        LocalDate lastPlayer = previous;
        for (int step = 0; step < 65; step++) {
            String endpoint = "/api/clubs/me/calendar/seasons/" + fixture.season() + "/progress";
            var boundary = progress.boundary(fixture.email(), fixture.season());
            api.perform(get(endpoint).with(user(fixture.email()))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.state").value(boundary.state().name()));
            if (boundary.state() == SportingSeasonProgressService.State.NEUTRAL_ROUND_READY) {
                assertFalse(boundary.date().isBefore(previous));
                var command = post(endpoint).with(user(fixture.email())).with(csrf())
                        .param("competitionId", boundary.competitionId().toString()).param("round", boundary.round().toString());
                api.perform(command).andExpect(status().isOk())
                        .andExpect(jsonPath("$.state").value("NEUTRAL_ROUND_PLAYED"));
                if (!calendar.isSeasonCompleted(fixture.season())) {
                    api.perform(command).andExpect(status().isConflict());
                }
                previous = boundary.date();
                continue;
            }
            var next = new SportingSeasonProgressService.Progress(boundary.state(), boundary.date(), boundary.matchId());
            if (next.state() == SportingSeasonProgressService.State.FINISHED) {
                if (!finalist) assertTrue(lastPlayer.isBefore(previous));
                assertTrue(calendar.isSeasonCompleted(fixture.season()));
                assertNotNull(reports.getReport(fixture.email(), fixture.season()));
                if (prepareAward) verifyDeferredForeignLeagues(fixture);
                return;
            }
            assertFalse(next.date().isBefore(previous));
            previous = next.date();
            var match = calendar.findFirstPlayerMatch(fixture.season()).orElseThrow();
            assertEquals(match.matchId(), next.matchId().longValue());
            lastPlayer = next.date();
            if ((ChampionsLeagueCalendarRepository.isEuropean(match.competitionCode()) && match.round() == 13)
                    || (match.isNationalCupFinal() && choice == EuropeanChoice.EUROPA_LEAGUE)) {
                playFinalLive(fixture, match);
                continue;
            }
            boolean wins = (match.competitionCode().equals(ChampionsLeagueCalendarRepository.CODE)
                    && (finalist || match.round() <= 6))
                    || (match.competitionCode().equals("NATIONAL_CUP") && choice != EuropeanChoice.CHAMPIONS_LEAGUE);
            boolean homeWins = match.playerAtHome() == wins;
            var score = new MatchScoreSimulator.Score(homeWins ? 2 : 0, homeWins ? 0 : 2);
            doReturn(score).when(simulator).simulate(anyDouble(), anyDouble(), any());
            doReturn(score).when(simulator).simulate(anyDouble(), anyDouble(), any(), eq(false), eq(90));
            if (match.isNationalCupFinal()) {
                doReturn(score).when(simulator).simulate(anyDouble(), anyDouble(), any(), eq(true), eq(90));
                clearInvocations(simulator);
            }
            api.perform(post("/api/clubs/me/calendar/matches/{matchId}/play", match.matchId())
                    .with(user(fixture.email())).with(csrf())).andExpect(status().isOk());
            assertNextPlayerMatchReady(fixture);
            if (match.isNationalCupFinal()) {
                verify(simulator).simulate(anyDouble(), anyDouble(), any(), eq(true), eq(90));
            }
            var result = simulation.playMatch(fixture.email(), match.matchId());
            assertEquals(result, simulation.playMatch(fixture.email(), match.matchId()));
            if (next.date().isBefore(LocalDate.of(2027, 5, 26))) assertFalse(calendar.isSeasonCompleted(fixture.season()));
        }
        fail("Le parcours dépasse les créneaux réservés de la saison complète.");
    }

    private int officialCount(long season) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM career_fixtures WHERE season_id = ? AND home_goals IS NOT NULL",
                Integer.class, season);
    }

    private void verifyDeferredForeignLeagues(Fixture fixture) {
        assertEquals(0, foreignMatchCount(fixture));
        long started = System.nanoTime();
        var prepared = seasons.prepareSeasonAward(fixture.email(), fixture.season());
        System.out.printf("SEASON-07A préparation internationale (transaction de test ouverte) : %.1f ms%n",
                (System.nanoTime() - started) / 1_000_000.0);
        assertEquals("AVAILABLE", prepared.status());
        assertEquals(prepared, seasons.prepareSeasonAward(fixture.email(), fixture.season()));
        var selection = participants.select(fixture.plan().format().teams() == 18 ? "France" : "Angleterre");
        int expectedMatches = selection.foreignParticipants().values().stream()
                .mapToInt(ids -> ids.size() * (ids.size() - 1)).sum();
        assertEquals(expectedMatches, foreignMatchCount(fixture));
        selection.foreignParticipants().forEach((league, ids) -> {
            var expected = new SeasonCalendarPlanner().plan(2026, ids.size()).dates(LEAGUE);
            assertEquals(expected, jdbc.queryForList("""
                    SELECT DISTINCT f.scheduled_on FROM career_fixtures f
                    JOIN career_competitions c ON c.id = f.competition_id
                    WHERE f.season_id = ? AND c.foreign_league_id = ? ORDER BY f.scheduled_on
                    """, LocalDate.class, fixture.season(), league));
            assertEquals(ids.size(), jdbc.queryForObject("""
                    SELECT COUNT(*) FROM career_competition_participants p
                    JOIN career_competitions c ON c.id = p.competition_id
                    WHERE c.season_id = ? AND c.foreign_league_id = ?
                    """, Integer.class, fixture.season(), league));
        });
        assertPersistedRest(fixture);
    }

    private int foreignMatchCount(Fixture fixture) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM career_fixtures WHERE season_id = ? AND foreign_fixture",
                Integer.class, fixture.season());
    }

    private void playFinalLive(Fixture fixture, CareerMatch match) throws Exception {
        String endpoint = "/api/clubs/me/calendar/matches/" + match.matchId() + "/live";
        api.perform(post(endpoint).with(user(fixture.email())).with(csrf())).andExpect(status().isOk());
        var kickoff = live.start(fixture.email(), match.matchId());
        int end = kickoff.endMinute();
        storeLiveState(match.matchId(), kickoff, end - 1, end, List.of());
        api.perform(post(endpoint + "/advance").with(user(fixture.email())).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("targetMinute", end))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.endMinute").value(end + 30));
        var lineup = LiveMatchSessionService.toLineup(match.playerAtHome() ? kickoff.home() : kickoff.away());
        var goal = new LiveMatchEngine.Event(end + 10, match.playerAtHome() ? LiveMatchEngine.Side.HOME
                : LiveMatchEngine.Side.AWAY, LiveMatchEngine.EventType.GOAL, lineup.starters().getFirst().id(), null);
        storeLiveState(match.matchId(), kickoff, end + 29, end + 30, List.of(goal));
        api.perform(post(endpoint + "/advance").with(user(fixture.email())).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("targetMinute", end + 30))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.finished").value(true));
        api.perform(post(endpoint + "/finish").with(user(fixture.email())).with(csrf())).andExpect(status().isOk());
        assertNextPlayerMatchReady(fixture);
        var result = live.finish(fixture.email(), match.matchId());
        assertEquals(result, live.finish(fixture.email(), match.matchId()));
        assertEquals(1, result.homeGoals() + result.awayGoals());
        assertEquals(1, jdbc.queryForObject("SELECT home_extra_goals + away_extra_goals FROM career_fixtures WHERE id = ?",
                Integer.class, match.matchId()));
    }

    private void assertNextPlayerMatchReady(Fixture fixture) {
        calendar.findFirstPlayerMatch(fixture.season()).ifPresent(scheduled ->
                assertEquals(scheduled.matchId(), seasons.findNextMatch(fixture.email()).orElseThrow().matchId()));
    }

    private void storeLiveState(long match, LiveMatchSessionService.Kickoff kickoff, int minute, int end,
            List<LiveMatchEngine.Event> events) {
        long seed = 0;
        long step = 0x9E3779B97F4A7C15L;
        while (true) {
            double roll = new SplittableRandom(seed ^ (step * (minute + 1))).nextDouble();
            if (roll > 0.6 && roll < 0.7) break;
            seed++;
        }
        var state = new LiveMatchEngine.State(minute, LiveMatchSessionService.toLineup(kickoff.home()),
                LiveMatchSessionService.toLineup(kickoff.away()), events, end);
        jdbc.update("UPDATE career_live_match_sessions SET progress = CAST(? AS jsonb) WHERE fixture_id = ?",
                json.writeValueAsString(Map.of("seed", seed, "state", state)), match);
    }

    private void assertEdition(Fixture fixture, List<ChampionsLeagueCalendarRepository.PlayedFixture> matches,
            SeasonCalendarPlan.Competition competition, int total) {
        assertEquals(total, matches.size());
        var dates = fixture.plan().slots(competition).stream().collect(java.util.stream.Collectors.toMap(
                SeasonCalendarPlan.Slot::round, SeasonCalendarPlan.Slot::date));
        for (var match : matches) {
            assertTrue(match.played());
            assertEquals(dates.get(match.round()), match.date());
        }
        var performanceTotals = jdbc.query("""
                SELECT f.id, c.complete, f.home_goals + f.away_goals AS official, COALESCE(SUM(p.goals), 0) AS individual
                FROM career_fixtures f JOIN career_match_coverage c ON c.fixture_id = f.id
                JOIN career_match_performances p ON p.fixture_id = f.id WHERE f.id IN (
                """ + String.join(", ", java.util.Collections.nCopies(matches.size(), "?")) + ")"
                + " GROUP BY f.id, c.complete",
                (row, index) -> row.getBoolean("complete") && row.getInt("official") == row.getInt("individual"),
                matches.stream().map(ChampionsLeagueCalendarRepository.PlayedFixture::id).toArray());
        assertEquals(total, performanceTotals.size());
        assertTrue(performanceTotals.stream().allMatch(Boolean::booleanValue));
    }

    private void assertPersistedRest(Fixture fixture) {
        var previous = new HashMap<Long, LocalDate>();
        jdbc.query("""
                SELECT side.team, f.scheduled_on
                FROM career_fixtures f
                CROSS JOIN LATERAL (VALUES (f.home_team_id), (f.away_team_id)) side(team)
                WHERE f.season_id = ?
                ORDER BY side.team, f.scheduled_on
                """, row -> {
            LocalDate date = row.getObject("scheduled_on", LocalDate.class);
            LocalDate last = previous.put(row.getLong("team"), date);
            assertFalse(date.isBefore(fixture.plan().startsOn()));
            assertFalse(date.isAfter(fixture.plan().endsOn()));
            if (last != null) assertTrue(ChronoUnit.DAYS.between(last, date) >= 3);
        }, fixture.season());
    }

    private static boolean isPlayerFinal(Fixture fixture, ChampionsLeagueCalendarRepository.PlayedFixture finalMatch) {
        return finalMatch.home() == fixture.player() || finalMatch.away() == fixture.player();
    }

    private Fixture createSeason(String country, int teams, EuropeanChoice choice, String scenario) {
        var selection = participants.select(country);
        String email = "coach-europe-" + country + "-" + scenario + "@example.test";
        var user = users.saveAndFlush(new User("Coach " + country + " " + scenario, email, "hash"));
        long owner = clubs.saveAndFlush(new Club(user, "Coach Europe", "Stade", "Ville", country)).getId();
        jdbc.update("UPDATE clubs SET european_choice = ? WHERE id = ?", choice.name(), owner);
        var plan = new SeasonCalendarPlanner().plan(2026, teams);
        long season = calendar.insertSeason(owner, plan.startsOn(), SportingSeasonFormat.forPlan(plan));
        long league = calendar.insertCompetition(season, "PILOT_LEAGUE", "Ligue de validation");
        long player = calendar.insertTeam(season, "Coach Europe", true);
        var teamIds = new ArrayList<Long>();
        teamIds.add(player);
        teamIds.addAll(snapshots.createTeams(season, selection.domesticOpponents()));
        calendar.insertFixtures(season, league, plan.dates(LEAGUE), new LeagueScheduleGenerator().generate(teamIds));
        cup.initializeFullCup(email, season, teamIds, plan.dates(NATIONAL_CUP), new Random(11));
        jdbc.update("""
                INSERT INTO club_players (club_id, player_id) SELECT ?, id FROM players WHERE real_club_id = ?
                """, owner, selection.domesticOpponents().getFirst());
        entities.clear();
        return new Fixture(email, owner, season, league, player, selection.replacedRealClubId(), plan);
    }

    @Test
    void rollsBackBothEditionsAndReplaysConcurrentCreationOnlyOnce() throws Exception {
        var fixture = transactions.execute(status -> createSeason("France", 18, EuropeanChoice.NONE, "rejeu"));
        var other = transactions.execute(status -> createSeason("Angleterre", 20, EuropeanChoice.NONE, "isolation"));
        assertThrows(IllegalArgumentException.class,
                () -> european.prepareFullSeason(other.email(), fixture.season(), fixture.plan(), new Random(42)));
        assertThrows(IllegalArgumentException.class, () -> progress.advance(other.email(), fixture.season()));

        jdbc.execute("""
                ALTER TABLE career_competition_matchdays ADD CONSTRAINT test_full_europe_reservation
                CHECK (round_no <> 13 OR scheduled_on <> DATE '2027-05-20')
                """);
        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> european.prepareFullSeason(fixture.email(), fixture.season(), fixture.plan(), new Random(42)));
            assertTrue(store.findCompetition(fixture.season()).isEmpty());
            assertTrue(store.findCompetition(fixture.season(), ChampionsLeagueCalendarRepository.EUROPA).isEmpty());
            assertTrue(store.findRankings(fixture.season()).isEmpty());
        } finally {
            jdbc.execute("ALTER TABLE career_competition_matchdays DROP CONSTRAINT test_full_europe_reservation");
        }

        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var workers = new SeasonWorkers()) {
            var first = workers.submit(() -> prepareTogether(fixture, ready, start));
            var second = workers.submit(() -> prepareTogether(fixture, ready, start));
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            assertEquals(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        }
        assertTrue(store.findCompetition(other.season()).isEmpty());
        assertTrue(store.load(store.findCompetition(fixture.season()).orElseThrow()).participants().stream()
                .noneMatch(p -> p.realClubId() == null));
        assertTrue(store.load(store.findCompetition(fixture.season(), ChampionsLeagueCalendarRepository.EUROPA)
                .orElseThrow()).participants().stream().noneMatch(p -> p.realClubId() == null));
    }

    @Test
    void neutralAdvanceRollsBackOnFailureAndConcurrentReplayStopsAtThePlayer() throws Exception {
        var fixture = transactions.execute(status -> createSeason("France", 18, EuropeanChoice.NONE, "avance"));
        european.prepareFullSeason(fixture.email(), fixture.season(), fixture.plan(), new Random(42));
        long nationalCup = jdbc.queryForObject("""
                SELECT id FROM career_competitions WHERE season_id = ? AND code = 'NATIONAL_CUP'
                """, Long.class, fixture.season());
        var preliminary = fixture.plan().dates(NATIONAL_CUP).getFirst();
        jdbc.update("""
                UPDATE career_fixtures SET home_goals = 0, away_goals = 0
                WHERE competition_id = ? AND scheduled_on < ?
                """, fixture.league(), preliminary);
        var nextKnown = calendar.findFirstPlayerMatch(fixture.season()).orElseThrow();
        assertTrue(nextKnown.scheduledOn().isAfter(preliminary));
        assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                () -> simulation.playMatch(fixture.email(), nextKnown.matchId()));
        assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                () -> live.start(fixture.email(), nextKnown.matchId()));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> reports.getReport(fixture.email(), fixture.season()));

        int before = officialCount(fixture.season());
        jdbc.execute("""
                ALTER TABLE career_fixtures ADD CONSTRAINT test_sporting_advance_rollback
                CHECK (competition_id <> %d OR round_no <> 2)
                """.formatted(nationalCup));
        try {
            assertThrows(DataIntegrityViolationException.class, () -> progress.advance(fixture.email(), fixture.season()));
            assertEquals(before, officialCount(fixture.season()));
            assertTrue(calendar.findNationalCupRound(fixture.season(), nationalCup, 2).isEmpty());
        } finally {
            jdbc.execute("ALTER TABLE career_fixtures DROP CONSTRAINT test_sporting_advance_rollback");
        }

        try (var workers = new SeasonWorkers()) {
            var first = workers.submit(() -> progress.advance(fixture.email(), fixture.season()));
            var second = workers.submit(() -> progress.advance(fixture.email(), fixture.season()));
            assertEquals(java.util.Set.of(SportingSeasonProgressService.State.NEUTRAL_ROUND_PLAYED,
                            SportingSeasonProgressService.State.PLAYER_MATCH_READY),
                    java.util.Set.of(first.get(30, TimeUnit.SECONDS).state(), second.get(30, TimeUnit.SECONDS).state()));
        }
        assertEquals(before + 2, officialCount(fixture.season()));
        assertEquals(8, calendar.findNationalCupRound(fixture.season(), nationalCup, 2).size());
        assertEquals(nextKnown.matchId(), progress.advance(fixture.email(), fixture.season()).matchId().longValue());
    }

    // ExecutorService.close() can wait indefinitely after a timed-out Future.get().
    private static final class SeasonWorkers implements AutoCloseable {
        private final ExecutorService executor = Executors.newFixedThreadPool(2,
                Thread.ofPlatform().daemon().name("season-worker-", 1).factory());

        <T> Future<T> submit(Callable<T> task) {
            return executor.submit(task);
        }

        @Override
        public void close() {
            executor.shutdownNow();
            try {
                assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS), "Season workers did not stop");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Interrupted while stopping season workers", interrupted);
            }
        }
    }

    private long prepareTogether(Fixture fixture, CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Départ concurrent indisponible.");
        european.prepareFullSeason(fixture.email(), fixture.season(), fixture.plan(), new Random(42));
        return store.findCompetition(fixture.season()).orElseThrow();
    }

    private record Division(String country, String source, String sourceId, String removedId, int size) {
    }

    private record Fixture(String email, long club, long season, long league, long player, long removed,
                           SeasonCalendarPlan plan) {
    }
}
