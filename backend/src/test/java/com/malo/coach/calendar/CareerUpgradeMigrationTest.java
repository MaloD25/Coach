package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.malo.coach.news.ClubNewsRepository;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import com.malo.coach.news.ClubNewsRepository.Score;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class CareerUpgradeMigrationTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Test
    void upgradesAPopulatedV24CareerAndKeepsAwardsDisabledForIncompleteCoverage() {
        var source = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        var jdbc = new JdbcTemplate(source);
        Flyway.configure().dataSource(source).target("24").load().migrate();

        LocalDate start = LocalDate.of(2026, 8, 15);
        long owner = jdbc.queryForObject("""
                INSERT INTO users (username, email, password_hash)
                VALUES ('legacy', 'legacy@test.fr', 'hash') RETURNING id
                """, Long.class);
        long club = jdbc.queryForObject("""
                INSERT INTO clubs (user_id, name, stadium_name, city, country)
                VALUES (?, 'Malo FC', 'Coach Arena', 'Montpellier', 'France') RETURNING id
                """, Long.class, owner);
        long player = jdbc.queryForObject("""
                INSERT INTO players (name, position, overall_rating)
                VALUES ('Buteur historique', 'BU', 80) RETURNING id
                """, Long.class);
        jdbc.update("INSERT INTO club_players (club_id, player_id) VALUES (?, ?)", club, player);
        var calendar = new CareerCalendarRepository(jdbc);
        long season = calendar.insertSeason(club, start);
        long own = calendar.insertTeam(season, "Malo FC", true);
        long rival = calendar.insertTeam(season, "Union Nord", false);
        long distantSeason = calendar.insertSeason(club, start.minusYears(1));
        long outsider = calendar.insertTeam(distantSeason, "Union Nord", false);
        long league = calendar.insertCompetition(season, "PILOT_LEAGUE", "Ligue pilote");
        long cup = calendar.insertCompetition(season, "NATIONAL_CUP", "Coupe nationale");
        long oldMatch = insertLeagueFixture(jdbc, season, league, 1, start, own, rival);
        long nextMatch = insertLeagueFixture(jdbc, season, league, 2, start.plusWeeks(1), own, rival);
        long followingMatch = insertLeagueFixture(jdbc, season, league, 3, start.plusDays(10), own, rival);
        calendar.insertNationalCupFixture(season, cup, 3, 1, start.plusWeeks(2), own, rival);
        long cupFinal = jdbc.queryForObject("""
                SELECT id FROM career_fixtures WHERE season_id = ? AND competition_id = ? AND round_no = 3 AND cup_slot = 1
                """, Long.class, season, cup);
        assertEquals(1, calendar.saveFixtureScore(oldMatch, 3, 1));
        assertEquals(1, calendar.saveNationalCupScore(cupFinal, new NationalCupMatchResolver.Result(
                1, 1, NationalCupMatchResolver.Side.HOME, new NationalCupMatchResolver.PenaltyScore(4, 3))));
        var stats = new CareerPlayerMatchStatsRepository(jdbc);
        assertEquals(1, stats.saveGoals(oldMatch, player, 3));
        var news = new ClubNewsRepository(jdbc);
        assertTrue(news.insert(club, new NewArticle("match:" + oldMatch, start, Category.MATCH,
                "Un résultat déjà publié", "Texte enregistré avant V25.",
                new Score("Malo FC", "Union Nord", 3, 1))));
        var originalArticle = jdbc.queryForMap("SELECT * FROM club_news WHERE club_id = ?", club);
        var originalScores = officialScores(jdbc, season);
        var originalScorers = new ClubHistoryRepository(jdbc).findHistoricalScorers(club);

        Flyway.configure().dataSource(source).target("25").load().migrate();
        assertTrue(jdbc.queryForList("SELECT * FROM career_match_coverage").isEmpty());
        var performances = new CareerMatchPerformanceRepository(jdbc);
        for (long match : List.of(nextMatch, followingMatch)) {
            assertEquals(1, calendar.saveFixtureScore(match, 1, 0));
            jdbc.update("INSERT INTO career_match_coverage (fixture_id, source) VALUES (?, 'QUICK')", match);
            assertEquals(2, jdbc.update("""
                    INSERT INTO career_match_performances
                        (fixture_id, team_id, player_number, player_name, position, minutes, goals)
                    SELECT id, home_team_id, ?, 'Buteur historique', 'BU', 90, 1
                    FROM career_fixtures WHERE id = ?
                    UNION ALL
                    SELECT id, away_team_id, 1, 'Buteur adverse', 'BU', 90, 0
                    FROM career_fixtures WHERE id = ?
                    """, player, match, match));
        }

        Flyway.configure().dataSource(source).target("27").load().migrate();
        jdbc.update("UPDATE clubs SET balance = 375 WHERE id = ?", club);
        Flyway.configure().dataSource(source).target("28").load().migrate();
        Flyway.configure().dataSource(source).target("29").load().migrate();
        jdbc.update("""
                UPDATE clubs SET logo_id = 'tour', home_kit_id = 'rayures', primary_color = '#a1b2c3',
                    secondary_color = '#112233', detail_color = '#DDEEFF'
                WHERE id = ?
                """, club);
        long legacyFullback = jdbc.queryForObject("""
                INSERT INTO players (name, position, overall_rating)
                VALUES ('Piston historique', 'DGL', 78) RETURNING id
                """, Long.class);
        jdbc.update("INSERT INTO club_players (club_id, player_id) VALUES (?, ?)", club, legacyFullback);
        jdbc.update("INSERT INTO player_secondary_positions VALUES (?, 'DDL'), (?, 'DD')", legacyFullback, legacyFullback);
        Flyway.configure().dataSource(source).target("31").load().migrate();
        jdbc.update("""
                INSERT INTO career_live_match_sessions (fixture_id, kickoff, progress)
                VALUES (?, '{"minute":0}'::jsonb, '{"minute":18}'::jsonb)
                """, oldMatch);
        var savedSession = jdbc.queryForMap("""
                SELECT kickoff::text, progress::text FROM career_live_match_sessions WHERE fixture_id = ?
                """, oldMatch);
        Flyway.configure().dataSource(source).target("38").load().migrate();
        var beforeV39 = jdbc.queryForList("SELECT * FROM career_fixtures ORDER BY id");
        Flyway.configure().dataSource(source).target("40").load().migrate();
        jdbc.update("""
                INSERT INTO club_kits (club_id, model_id, primary_color, secondary_color, detail_color)
                VALUES (?, 'diagonale', '#445566', '#778899', '#ABCDEF')
                """, club);
        jdbc.update("""
                INSERT INTO club_economy_transactions (club_id, source_type, source_id, amount)
                VALUES (?, 'KIT_PURCHASE', 3, -5000)
                """, club);
        var previousKits = jdbc.queryForList("SELECT * FROM club_kits WHERE club_id = ? ORDER BY model_id", club);
        var previousDebits = jdbc.queryForList("SELECT * FROM club_economy_transactions WHERE club_id = ?", club);
        Flyway.configure().dataSource(source).load().migrate();
        assertEquals(Map.of("username", "legacy", "email", "legacy@test.fr", "password_hash", "hash",
                "match_speed", 1, "ballon_or_animation", true, "reduced_motion", false,
                "confirm_quick_simulation", false, "pack_notifications", false, "session_version", 0L),
                jdbc.queryForMap("""
                        SELECT username, email, password_hash, match_speed, ballon_or_animation, reduced_motion,
                               confirm_quick_simulation, pack_notifications, session_version
                        FROM users WHERE id = ?
                        """, owner));
        assertEquals(beforeV39, jdbc.queryForList("SELECT * FROM career_fixtures ORDER BY id"));
        assertEquals(SportingSeasonFormat.LEGACY, calendar.findSeasonForClub(club, season).orElseThrow().format());
        var migratedFinal = calendar.findNationalCupRound(season, cup, 3).getFirst();
        assertEquals(cupFinal, migratedFinal.id());
        assertFalse(migratedFinal.homeRealOpponent());
        assertFalse(migratedFinal.awayRealOpponent());
        assertEquals(savedSession, jdbc.queryForMap("""
                SELECT kickoff::text, progress::text FROM career_live_match_sessions WHERE fixture_id = ?
                """, oldMatch));
        assertEquals(List.of(own, rival, outsider), jdbc.queryForList("""
                SELECT id FROM career_teams WHERE real_club_id IS NULL AND opponent_career_club_id IS NULL ORDER BY id
                """, Long.class));
        assertTrue(jdbc.queryForList("SELECT * FROM career_opponent_rosters").isEmpty());
        assertEquals("DG", jdbc.queryForObject("SELECT position FROM players WHERE id = ?", String.class, legacyFullback));
        assertEquals(List.of("DD"), jdbc.queryForList(
                "SELECT position FROM player_secondary_positions WHERE player_id = ?", String.class, legacyFullback));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM club_players WHERE club_id = ? AND player_id = ?", Integer.class, club, legacyFullback));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE players SET position = 'DDL' WHERE id = ?", legacyFullback));
        assertEquals(375L, jdbc.queryForObject("SELECT balance FROM clubs WHERE id = ?", Long.class, club));
        assertEquals(1, jdbc.queryForObject("SELECT stadium_level FROM clubs WHERE id = ?", Integer.class, club));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE clubs SET stadium_level = 6 WHERE id = ?", club));
        assertEquals(previousDebits, jdbc.queryForList("SELECT * FROM club_economy_transactions WHERE club_id = ?", club));
        assertEquals(previousKits, jdbc.queryForList("SELECT * FROM club_kits WHERE club_id = ? ORDER BY model_id", club));
        assertEquals("tour", jdbc.queryForObject("SELECT logo_id FROM clubs WHERE id = ?", String.class, club));
        assertNull(jdbc.queryForObject("SELECT logo_primary_color FROM clubs WHERE id = ?", String.class, club));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE clubs SET logo_primary_color = '#123456' WHERE id = ?", club));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE clubs SET logo_id = 'wolf' WHERE id = ?", club));
        assertEquals("rayures", jdbc.queryForObject("SELECT home_kit_id FROM clubs WHERE id = ?", String.class, club));
        assertEquals(List.of(Map.of("model_id", "rayures", "primary_color", "#a1b2c3",
                        "secondary_color", "#112233", "detail_color", "#DDEEFF")),
                jdbc.queryForList("""
                        SELECT model_id, primary_color, secondary_color, detail_color FROM club_kits
                        WHERE club_id = ? AND model_id = 'rayures'
                        """, club));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE clubs SET home_kit_id = 'classique' WHERE id = ?", club));
        assertEquals(0L, jdbc.queryForObject("SELECT supporters_count FROM clubs WHERE id = ?", Long.class, club));
        assertTrue(jdbc.queryForList("SELECT * FROM club_supporter_events").isEmpty());
        assertEquals(club, jdbc.queryForObject("SELECT club_id FROM career_seasons WHERE id = ?", Long.class, season));
        assertEquals(2L, jdbc.queryForObject("SELECT COUNT(*) FROM career_seasons WHERE club_id = ?", Long.class, club));
        assertEquals("Malo FC", jdbc.queryForObject("SELECT name FROM clubs WHERE user_id = ?", String.class, owner));
        assertEquals("Buteur historique", jdbc.queryForObject("""
                SELECT p.name FROM players p JOIN club_players cp ON cp.player_id = p.id
                WHERE cp.club_id = ? AND p.id = ?
                """, String.class, club, player));
        assertEquals(originalScores.getFirst(), officialScores(jdbc, season).getFirst());
        assertEquals(originalScores.getLast(), officialScores(jdbc, season).getLast());
        assertEquals(originalScorers, new ClubHistoryRepository(jdbc).findHistoricalScorers(club));
        assertEquals(originalArticle, jdbc.queryForMap("SELECT * FROM club_news WHERE club_id = ?", club));
        var migratedArticle = news.findLatest(club, 10).getFirst();
        assertEquals("Un résultat déjà publié", migratedArticle.title());
        assertNull(migratedArticle.homeClubLogoId());
        assertNull(migratedArticle.awayClubLogoId());
        assertEquals(List.of(nextMatch, followingMatch), jdbc.queryForList("""
                SELECT fixture_id FROM career_match_coverage ORDER BY fixture_id
                """, Long.class));
        assertEquals(4L, jdbc.queryForObject("SELECT COUNT(*) FROM career_match_performances", Long.class));

        var repository = new CareerAwardRepository(jdbc);
        var period = repository.period(season, league, start.withDayOfMonth(1), start.plusMonths(1).withDayOfMonth(1));
        assertTrue(period.closed());
        assertFalse(period.covered());
        assertTrue(calendar.isSeasonCompleted(season));
        assertEquals(2, repository.rankings(season, null, start, start.plusYears(1),
                null, null, true, 2, 120, false).getFirst().appearances());
        var awards = new CareerAwardService(repository, calendar, new CareerSeasonReportRepository(jdbc),
                new InternationalBallonOrRepository(jdbc), new BallonOrSnapshotRepository(jdbc, new tools.jackson.databind.ObjectMapper()));
        assertTrue(awards.leagueProgress(performances.findMatch(followingMatch), start).grants().isEmpty());
        assertTrue(awards.nextSeason(season, start, start.plusYears(1)).isEmpty());
        assertTrue(jdbc.queryForList("SELECT * FROM career_player_awards").isEmpty());

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO career_match_performances
                    (fixture_id, team_id, player_number, player_name, position, minutes, goals)
                VALUES (?, ?, 2, 'Hors rencontre', 'BU', 90, 0)
                """, nextMatch, outsider));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                UPDATE career_match_performances SET team_id = ? WHERE fixture_id = ? AND team_id = ?
                """, outsider, nextMatch, rival));
        assertEquals(4L, jdbc.queryForObject("SELECT COUNT(*) FROM career_match_performances", Long.class));

        long full = calendar.insertSeason(club, start.plusDays(1), SportingSeasonFormat.FULL_18);
        assertEquals(SportingSeasonFormat.FULL_18, calendar.findLatestSeason(club).orElseThrow().format());
        assertFalse(calendar.isSeasonCompleted(full));
    }

    private long insertLeagueFixture(JdbcTemplate jdbc, long season, long league, int round,
            LocalDate date, long home, long away) {
        return jdbc.queryForObject("""
                INSERT INTO career_fixtures (season_id, competition_id, round_no, scheduled_on, home_team_id, away_team_id)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, season, league, round, date, home, away);
    }

    private List<Map<String, Object>> officialScores(JdbcTemplate jdbc, long season) {
        return jdbc.queryForList("""
                SELECT id, home_goals, away_goals, home_penalties, away_penalties
                FROM career_fixtures WHERE season_id = ? ORDER BY id
                """, season);
    }
}
