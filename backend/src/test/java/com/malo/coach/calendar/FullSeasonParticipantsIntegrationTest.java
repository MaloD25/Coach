package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {"coach.catalog.import.enabled=false", "coach.catalog.organizations-import.enabled=false",
        "coach.champions-league.enabled=false", "coach.europa-league.enabled=false"})
@Testcontainers
class FullSeasonParticipantsIntegrationTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired private FullSeasonParticipants fullSeasonParticipants;
    @Autowired private CareerSeasonService seasons;
    @Autowired private CareerCalendarRepository calendar;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entities;
    @Autowired private UserRepository users;
    @Autowired private ClubRepository clubs;


    @Autowired private CareerOpponentRosterService snapshots;
    @Autowired private CareerMatchSimulationService simulation;
    @Autowired private LiveMatchSessionService live;
    @Autowired private TransactionTemplate transactions;

    private static final List<FullDivision> DIVISIONS = List.of(
                new FullDivision("France", "api-football", "61", "1298", 18),
                new FullDivision("Angleterre", "wikidata", "Q9448", "1346", 20),
                new FullDivision("Allemagne", "wikidata", "Q82595", "185", 18),
                new FullDivision("Italy", "api-football", "135", "512", 20),
                new FullDivision("Espagne", "wikidata", "Q324867", "535", 20));

    private static final LinkedHashMap<String, Long> leagueIds = new LinkedHashMap<>();
    private static final LinkedHashMap<String, Long> replacedIds = new LinkedHashMap<>();

    @BeforeAll
    static void prepareCatalog(@Autowired TransactionTemplate transactions, @Autowired JdbcTemplate jdbc) {
        transactions.executeWithoutResult(status -> insertCatalog(jdbc));
    }

    private static void insertCatalog(JdbcTemplate jdbc) {
        for (var division : DIVISIONS) {
            long leagueId = jdbc.queryForObject("""
                    INSERT INTO leagues (name, country, division_level, source, source_league_id)
                    VALUES (?, ?, 1, ?, ?) RETURNING id
                    """, Long.class, "Division " + division.country(), division.country(),
                    division.source(), division.sourceId());
            leagueIds.put(division.country(), leagueId);
            for (int index = 0; index < division.teamCount(); index++) {
                long clubId = insertPlayableClub(jdbc, leagueId, "Club " + division.country() + " " + index);
                String sourceId = index == 0 ? division.replacementId() : "fixture-" + clubId;
                jdbc.update("UPDATE real_clubs SET source = 'api-football', source_club_id = ? WHERE id = ?",
                        sourceId, clubId);
                if (index == 0) replacedIds.put(division.country(), clubId);
            }
        }

    }

    @Test
    @Transactional
    void selectsACompleteCatalogWithoutChangingThePlayableSeason() {
        var selected = fullSeasonParticipants.select("France");
        assertEquals(leagueIds.get("France").longValue(), selected.domesticLeagueId());
        assertEquals(replacedIds.get("France").longValue(), selected.replacedRealClubId());
        assertEquals(18, selected.domesticParticipants().size());
        for (var division : DIVISIONS.subList(1, DIVISIONS.size())) {
            var foreign = selected.foreignParticipants().get(leagueIds.get(division.country()));
            assertEquals(division.teamCount(), foreign.size());
            assertTrue(foreign.contains(replacedIds.get(division.country())));
        }
        assertEquals(18, jdbc.queryForObject("SELECT count(*) FROM real_clubs WHERE league_id = ?", Integer.class,
                selected.domesticLeagueId()));
        assertEquals(11, jdbc.queryForObject("SELECT count(*) FROM players WHERE real_club_id = ?", Integer.class,
                selected.replacedRealClubId()));

        String email = "coach-full-catalog@example.test";
        var user = users.saveAndFlush(new User("Coach catalogue", email, "hash"));
        clubs.saveAndFlush(new Club(user, "Coach FC", "Stade", "Ville", "France"));
        long seasonId = seasons.initializePilotSeason(email).seasonId();
        assertEquals(7, calendar.findRealOpponentIds(seasonId).size());
        assertEquals(56, seasons.findLeagueMatches(email).size());
    }

    @ParameterizedTest
    @CsvSource({"France,18,34,306", "Angleterre,20,38,380"})
    @Transactional
    void settlesQuickAndLiveRoundsAndClosesTheLeague(String country, int teams, int rounds, int total) {
        var league = createValidationLeague(country, "rounds");
        assertEquals(total, calendar.findLeagueMatches(league.season()).size());
        assertEquals(teams, calendar.findLeagueParticipantIds(league.season(), league.competition()).size());
        assertEquals(teams, calendar.findPilotLeagueStandings(league.season()).size());
        assertEquals(teams - 1, calendar.findRealOpponentIds(league.season()).size());
        assertEquals(teams - 1, jdbc.queryForObject("""
                SELECT COUNT(DISTINCT t.id) FROM career_teams t
                JOIN career_opponent_players p ON p.career_club_id = t.opponent_career_club_id AND p.real_club_id = t.real_club_id
                WHERE t.season_id = ?
                """, Integer.class, league.season()));
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM career_teams WHERE season_id = ? AND real_club_id = ?
                """, Integer.class, league.season(), league.replaced()));
        assertFalse(calendar.isCompetitionCompleted(league.competition()));

        long first = nextMatch(league);
        long started = System.nanoTime();
        var quick = simulation.playMatch(league.email(), first);
        if (teams == 20) {
            System.out.printf("SEASON-03 règlement rapide à 20, transaction de test ouverte : %.1f ms%n",
                    (System.nanoTime() - started) / 1_000_000.0);
        }
        assertEquals(quick, simulation.playMatch(league.email(), first));
        assertRoundCovered(league, 1, teams / 2);
        assertStandings(league, teams, 1);

        long second = nextMatch(league);
        live.start(league.email(), second);
        live.advance(league.email(), second, 99);
        var liveResult = live.finish(league.email(), second);
        assertEquals(liveResult, live.finish(league.email(), second));
        assertEquals("LIVE", jdbc.queryForObject("SELECT source FROM career_match_coverage WHERE fixture_id = ?",
                String.class, second));
        assertRoundCovered(league, 2, teams / 2);
        assertStandings(league, teams, 2);

        // Les journées intermédiaires sont des résultats de fixture, sans inventer de relevés historiques.
        jdbc.update("""
                UPDATE career_fixtures SET home_goals = 1, away_goals = 1
                WHERE competition_id = ? AND round_no > 2 AND round_no < ?
                """, league.competition(), rounds);
        assertFalse(calendar.isCompetitionCompleted(league.competition()));
        assertEquals(rounds, calendar.findFirstPlayerMatch(league.season()).orElseThrow().round());
        simulation.playMatch(league.email(), nextMatch(league));
        assertRoundCovered(league, rounds, teams / 2);
        assertStandings(league, teams, rounds);
        assertTrue(calendar.isCompetitionCompleted(league.competition()));
        assertFalse(calendar.isSeasonCompleted(league.season()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "duplicate", "official"})
    @Transactional
    void rejectsInconsistentRoundsBeforeWritingAnyScore(String corruption) {
        var league = createValidationLeague("France", corruption);
        long playerMatch = nextMatch(league);
        var neutral = calendar.findRoundMatches(league.season(), league.competition(), 1).stream()
                .filter(fixture -> fixture.fixtureId() != playerMatch).toList();
        var fixture = neutral.getFirst();
        switch (corruption) {
            case "missing" -> jdbc.update("DELETE FROM career_fixtures WHERE id = ?", fixture.fixtureId());
            case "duplicate" -> jdbc.update("UPDATE career_fixtures SET away_team_id = ? WHERE id = ?",
                    neutral.getLast().awayTeamId(), fixture.fixtureId());
            case "official" -> calendar.saveFixtureScore(fixture.fixtureId(), 1, 0);
            default -> throw new AssertionError(corruption);
        }
        var error = assertThrows(IllegalStateException.class, () -> simulation.playMatch(league.email(), playerMatch));
        String message = switch (corruption) {
            case "missing" -> "incomplète";
            case "duplicate" -> "plusieurs fois";
            default -> "déjà officialisée";
        };
        assertTrue(error.getMessage().contains(message), error::getMessage);
        assertEquals(corruption.equals("official") ? 1 : 0, officialFixtures(league));
    }

    @Test
    void rollsBackAFullRoundThenSettlesConcurrentRequestsOnce() throws Exception {
        var league = transactions.execute(status -> createValidationLeague("Angleterre", "concurrent"));
        var other = transactions.execute(status -> createValidationLeague("France", "other"));
        long playerMatch = nextMatch(league);
        assertThrows(CareerMatchSimulationService.MatchNotFoundException.class,
                () -> simulation.playMatch(other.email(), playerMatch));

        long lastFixture = calendar.findRoundFixtureIds(league.season(), league.competition(), 1).getLast();
        // La contrainte s'applique à la dernière écriture après les premiers scores de la journée.
        jdbc.execute("""
                ALTER TABLE career_fixtures ADD CONSTRAINT test_full_round_write_failure
                CHECK (id <> %d OR home_goals IS NULL)
                """.formatted(lastFixture));
        try {
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                    () -> simulation.playMatch(league.email(), playerMatch));
            assertEquals(0, officialFixtures(league));
            assertEquals(0, coverageCount(league, 1));
        } finally {
            jdbc.execute("ALTER TABLE career_fixtures DROP CONSTRAINT test_full_round_write_failure");
        }

        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> playTogether(league, playerMatch, ready, start));
            var second = workers.submit(() -> playTogether(league, playerMatch, ready, start));
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            assertEquals(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        }

        assertEquals(10, officialFixtures(league));
        assertEquals(0, officialFixtures(other));
        assertRoundCovered(league, 1, 10);
        assertStandings(league, 20, 1);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM club_supporter_events WHERE club_id = ?",
                Integer.class, league.club()));
        var official = calendar.findPlayablePlayerFixture(league.club(), playerMatch).orElseThrow();
        boolean won = official.playerAtHome() ? official.homeGoals() > official.awayGoals()
                : official.awayGoals() > official.homeGoals();
        assertEquals(won ? 1 : 0, jdbc.queryForObject("SELECT COUNT(*) FROM club_economy_transactions WHERE club_id = ?",
                Integer.class, league.club()));
    }

    private CareerMatchSimulationService.MatchResult playTogether(ValidationLeague league, long match,
            CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Départ concurrent indisponible.");
        return simulation.playMatch(league.email(), match);
    }

    private ValidationLeague createValidationLeague(String country, String scenario) {
        var selection = fullSeasonParticipants.select(country);
        String email = "coach-" + country + "-" + scenario + "@example.test";
        var user = users.saveAndFlush(new User("Coach " + country + " " + scenario, email, "hash"));
        long club = clubs.saveAndFlush(new Club(user, "Coach validation", "Stade", "Ville", country)).getId();
        var firstDate = LocalDate.of(2026, 8, 15);
        long season = calendar.insertSeason(club, firstDate);
        long competition = calendar.insertCompetition(season, "PILOT_LEAGUE", "Ligue de validation");
        var teams = new ArrayList<Long>();
        teams.add(calendar.insertTeam(season, "Coach validation", true));
        teams.addAll(snapshots.createTeams(season, selection.domesticOpponents()));
        calendar.insertFixtures(season, competition, firstDate, new LeagueScheduleGenerator().generate(teams));
        calendar.insertTeam(season, "Équipe hors championnat", false);
        jdbc.update("""
                INSERT INTO club_players (club_id, player_id)
                SELECT ?, id FROM players WHERE real_club_id = ?
                """, club, selection.domesticOpponents().getFirst());
        entities.clear();
        return new ValidationLeague(email, club, season, competition, selection.replacedRealClubId());
    }

    private long nextMatch(ValidationLeague league) {
        return calendar.findFirstPlayerMatch(league.season()).orElseThrow().matchId();
    }

    private int officialFixtures(ValidationLeague league) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM career_fixtures WHERE competition_id = ? AND home_goals IS NOT NULL
                """, Integer.class, league.competition());
    }

    private int coverageCount(ValidationLeague league, int round) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM career_match_coverage c JOIN career_fixtures f ON f.id = c.fixture_id
                WHERE f.competition_id = ? AND f.round_no = ? AND c.complete
                """, Integer.class, league.competition(), round);
    }

    private void assertRoundCovered(ValidationLeague league, int round, int matches) {
        assertEquals(matches, coverageCount(league, round));
        var sides = jdbc.query("""
                SELECT score.goals, COUNT(p.fixture_id) AS appearances,
                       COALESCE(SUM(p.goals), 0) AS individual_goals, COALESCE(MIN(p.minutes), 0) AS min_minutes
                FROM career_fixtures f
                CROSS JOIN LATERAL (VALUES (f.home_team_id, f.home_goals), (f.away_team_id, f.away_goals))
                     AS score(team_id, goals)
                LEFT JOIN career_match_performances p ON p.fixture_id = f.id AND p.team_id = score.team_id
                WHERE f.competition_id = ? AND f.round_no = ?
                GROUP BY f.id, score.team_id, score.goals
                """, (row, index) -> new RoundPerformance(row.getInt("goals"), row.getInt("appearances"),
                        row.getInt("individual_goals"), row.getInt("min_minutes")), league.competition(), round);
        assertEquals(matches * 2, sides.size());
        for (var side : sides) {
            assertTrue(side.appearances() >= 11);
            assertTrue(side.minMinutes() > 0);
            assertEquals(side.goals(), side.individualGoals());
        }
    }

    private void assertStandings(ValidationLeague league, int teams, int played) {
        var standings = calendar.findPilotLeagueStandings(league.season());
        assertEquals(teams, standings.size());
        assertEquals(1, standings.stream().filter(CareerLeagueStanding::playerControlled).count());
        assertEquals(standings, standings.stream().sorted(
                Comparator.comparingInt(CareerLeagueStanding::points).reversed()
                        .thenComparing(Comparator.comparingInt(CareerLeagueStanding::goalDifference).reversed())
                        .thenComparing(Comparator.comparingInt(CareerLeagueStanding::goalsFor).reversed())
                        .thenComparing(CareerLeagueStanding::teamName)
                        .thenComparingLong(CareerLeagueStanding::teamId)).toList());
        for (int index = 0; index < standings.size(); index++) {
            var row = standings.get(index);
            var results = jdbc.query("""
                    SELECT CASE WHEN home_team_id = ? THEN home_goals ELSE away_goals END AS scored,
                           CASE WHEN home_team_id = ? THEN away_goals ELSE home_goals END AS conceded
                    FROM career_fixtures
                    WHERE competition_id = ? AND ? IN (home_team_id, away_team_id) AND home_goals IS NOT NULL
                    """, (result, number) -> new MatchScoreSimulator.Score(result.getInt("scored"),
                            result.getInt("conceded")), row.teamId(), row.teamId(), league.competition(), row.teamId());
            int wins = (int) results.stream().filter(score -> score.homeGoals() > score.awayGoals()).count();
            int draws = (int) results.stream().filter(score -> score.homeGoals() == score.awayGoals()).count();
            int scored = results.stream().mapToInt(MatchScoreSimulator.Score::homeGoals).sum();
            int conceded = results.stream().mapToInt(MatchScoreSimulator.Score::awayGoals).sum();
            assertEquals(index + 1, row.position());
            assertEquals(played, results.size());
            assertEquals(played, row.played());
            assertEquals(wins, row.wins());
            assertEquals(draws, row.draws());
            assertEquals(played - wins - draws, row.losses());
            assertEquals(scored, row.goalsFor());
            assertEquals(conceded, row.goalsAgainst());
            assertEquals(scored - conceded, row.goalDifference());
            assertEquals(wins * 3 + draws, row.points());
        }
    }

    private record ValidationLeague(String email, long club, long season, long competition, long replaced) {
    }

    private record RoundPerformance(int goals, int appearances, int individualGoals, int minMinutes) {
    }

    private record FullDivision(String country, String source, String sourceId, String replacementId, int teamCount) {
    }

    private static long insertPlayableClub(JdbcTemplate jdbc, long leagueId, String name) {
        long clubId = jdbc.queryForObject("INSERT INTO real_clubs (name, league_id) VALUES (?, ?) RETURNING id",
                Long.class, name, leagueId);
        jdbc.update("""
                INSERT INTO players (name, position, overall_rating, real_club_id)
                SELECT 'Joueur ' || number, CASE WHEN number = 1 THEN 'G' ELSE 'DC' END, 70, ?
                FROM generate_series(1, 11) AS player(number)
                """, clubId);
        return clubId;
    }
}
