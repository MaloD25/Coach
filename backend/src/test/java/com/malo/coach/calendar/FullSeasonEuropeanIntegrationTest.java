package com.malo.coach.calendar;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doReturn;

@SpringBootTest(properties = {"coach.catalog.import.enabled=false", "coach.catalog.organizations-import.enabled=false",
        "coach.champions-league.enabled=true", "coach.europa-league.enabled=true"})
@Testcontainers
class FullSeasonEuropeanIntegrationTest {
    @Container static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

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
    @Autowired private ChampionsLeaguePlayService play;
    @Autowired private CareerMatchSimulationService simulation;
    @Autowired private LiveMatchSessionService live;
    @Autowired private ObjectMapper json;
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
    @CsvSource({"France,18,CHAMPIONS_LEAGUE", "Angleterre,20,EUROPA_LEAGUE"})
    @Transactional
    void playsBothEditionsOnTheReservedDates(String country, int teams, EuropeanChoice choice) {
        var fixture = createSeason(country, teams, choice, "parcours");
        european.prepareFullSeason(fixture.email(), fixture.season(), fixture.plan(), new Random(42));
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

        // Les dates restent réelles. Le règlement du championnat n'est pas le sujet de ce test.
        jdbc.update("UPDATE career_fixtures SET home_goals = 0, away_goals = 0 WHERE competition_id = ?", fixture.league());
        var firstDate = c1Initial.matchdays().getFirst().date();
        play.advanceNeutralThrough(fixture.email(), fixture.season(), firstDate.minusDays(1));
        assertTrue(store.matches(c1).stream().noneMatch(ChampionsLeagueCalendarRepository.PlayedFixture::played));
        runEditions(fixture, choice);

        var resultsC1 = store.matches(c1);
        var resultsC3 = store.matches(c3);
        assertEdition(fixture, resultsC1, CHAMPIONS_LEAGUE, 101);
        assertEdition(fixture, resultsC3, EUROPA_LEAGUE, 29);
        assertEquals(c1Initial.matchdays(), store.load(c1).matchdays());
        assertEquals(c3Initial.matchdays(), store.load(c3).matchdays());
        assertEquals(LocalDate.of(2027, 5, 26), resultsC1.getLast().date());
        assertEquals(LocalDate.of(2027, 5, 20), resultsC3.getLast().date());
        assertFalse(isPlayerFinal(fixture, resultsC3.getLast()));
        assertEquals(choice == EuropeanChoice.CHAMPIONS_LEAGUE, isPlayerFinal(fixture, resultsC1.getLast()));
        assertPersistedRest(fixture);

        european.prepareFullSeason(fixture.email(), fixture.season(), fixture.plan(), new Random(99));
        play.advanceNeutralThrough(fixture.email(), fixture.season(), fixture.plan().endsOn());
        assertEquals(resultsC1, store.matches(c1));
        assertEquals(resultsC3, store.matches(c3));
        assertEquals(choice == EuropeanChoice.CHAMPIONS_LEAGUE ? 1 : 0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM club_economy_transactions WHERE club_id = ? AND source_type = 'COMPETITION_TITLE'
                """, Integer.class, fixture.club()));
    }

    private void runEditions(Fixture fixture, EuropeanChoice choice) {
        for (int played = 0; played <= 13; played++) {
            play.advanceNeutralThrough(fixture.email(), fixture.season(), fixture.plan().endsOn());
            var next = calendar.findFirstPlayerMatch(fixture.season());
            if (next.isEmpty()) return;
            var match = next.orElseThrow();
            assertTrue(ChampionsLeagueCalendarRepository.isEuropean(match.competitionCode()));
            if (match.round() == 13) {
                playFinalLive(fixture, match);
            } else {
                // La C1 va jusqu'en finale. En C3, le club perd les deux manches du premier tour.
                boolean homeWins = match.playerAtHome() == (choice == EuropeanChoice.CHAMPIONS_LEAGUE);
                doReturn(new MatchScoreSimulator.Score(homeWins ? 2 : 0, homeWins ? 0 : 2)).when(simulator)
                        .simulate(anyDouble(), anyDouble(), any(), eq(false), eq(90));
                var result = simulation.playMatch(fixture.email(), match.matchId());
                assertEquals(result, simulation.playMatch(fixture.email(), match.matchId()));
            }
        }
        fail("Le parcours européen dépasse les 13 créneaux réservés.");
    }

    private void playFinalLive(Fixture fixture, CareerMatch match) {
        var kickoff = live.start(fixture.email(), match.matchId());
        int end = kickoff.endMinute();
        storeLiveState(match.matchId(), kickoff, end - 1, end, List.of());
        assertEquals(end + 30, live.advance(fixture.email(), match.matchId(), end).endMinute());
        var lineup = LiveMatchSessionService.toLineup(match.playerAtHome() ? kickoff.home() : kickoff.away());
        var goal = new LiveMatchEngine.Event(end + 10, match.playerAtHome() ? LiveMatchEngine.Side.HOME
                : LiveMatchEngine.Side.AWAY, LiveMatchEngine.EventType.GOAL, lineup.starters().getFirst().id(), null);
        storeLiveState(match.matchId(), kickoff, end + 29, end + 30, List.of(goal));
        assertTrue(live.advance(fixture.email(), match.matchId(), end + 30).finished());
        var result = live.finish(fixture.email(), match.matchId());
        assertEquals(result, live.finish(fixture.email(), match.matchId()));
        assertEquals(1, result.homeGoals() + result.awayGoals());
        assertEquals(1, jdbc.queryForObject("SELECT home_extra_goals + away_extra_goals FROM career_fixtures WHERE id = ?",
                Integer.class, match.matchId()));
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
                WHERE f.season_id = ? AND NOT f.foreign_fixture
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
        long season = calendar.insertSeason(owner, plan.startsOn());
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
        assertThrows(IllegalArgumentException.class, () -> play.advanceNeutralThrough(other.email(), fixture.season(), fixture.plan().endsOn()));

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
        try (var workers = Executors.newFixedThreadPool(2)) {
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
