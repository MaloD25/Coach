package com.malo.coach.news;

import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ClubMatchHistory {

    private static final String MATCHES = """
            FROM career_seasons s
            JOIN career_teams t ON t.season_id = s.id AND t.player_controlled
            JOIN career_fixtures f ON f.season_id = s.id
                AND t.id IN (f.home_team_id, f.away_team_id)
            WHERE s.club_id = ? AND f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
              AND (f.scheduled_on, f.id) < (?, ?)
            """;

    private final JdbcTemplate jdbc;

    ClubMatchHistory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Totals before(long clubId, LocalDate date, long fixtureId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS played, COALESCE(SUM(scored), 0) AS goals,
                    COUNT(*) FILTER (WHERE scored > conceded) AS wins,
                    MAX(scored - conceded) FILTER (WHERE scored > conceded) AS best_win,
                    MAX(conceded - scored) FILTER (WHERE conceded > scored) AS worst_loss,
                    MAX(scored + conceded) AS most_goals
                FROM (
                    SELECT CASE WHEN t.id = f.home_team_id THEN f.home_goals ELSE f.away_goals END AS scored,
                        CASE WHEN t.id = f.home_team_id THEN f.away_goals ELSE f.home_goals END AS conceded
                """ + MATCHES + """
                ) AS results
                """, (row, index) -> new Totals(row.getLong("played"), row.getLong("goals"), row.getLong("wins"),
                        row.getObject("best_win", Integer.class), row.getObject("worst_loss", Integer.class),
                        row.getObject("most_goals", Integer.class)),
                clubId, date, fixtureId);
    }

    List<Result> recentBefore(long clubId, LocalDate date, long fixtureId) {
        return jdbc.query("""
                SELECT CASE WHEN t.id = f.home_team_id THEN f.home_goals ELSE f.away_goals END,
                    CASE WHEN t.id = f.home_team_id THEN f.away_goals ELSE f.home_goals END
                """ + MATCHES + """
                ORDER BY f.scheduled_on DESC, f.id DESC LIMIT 15
                """, (row, index) -> new Result(row.getInt(1), row.getInt(2)), clubId, date, fixtureId);
    }

    List<Scorer> scorers(long clubId, LocalDate from, LocalDate to, long fixtureId) {
        return jdbc.query("""
                SELECT p.id, p.name, SUM(stats.goals) AS goals,
                    COALESCE(SUM(stats.goals) FILTER (WHERE f.id = ?), 0) AS current_goals,
                    COUNT(*) FILTER (WHERE stats.goals > 0 AND
                        CASE WHEN t.id = f.home_team_id THEN f.home_goals > f.away_goals
                            ELSE f.away_goals > f.home_goals END) AS scoring_wins
                FROM career_player_match_stats stats
                JOIN players p ON p.id = stats.player_id
                JOIN career_fixtures f ON f.id = stats.fixture_id
                JOIN career_seasons s ON s.id = f.season_id
                JOIN career_teams t ON t.season_id = s.id AND t.player_controlled
                    AND t.id IN (f.home_team_id, f.away_team_id)
                WHERE s.club_id = ? AND f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
                  AND f.scheduled_on >= ? AND (f.scheduled_on, f.id) <= (?, ?)
                GROUP BY p.id, p.name
                HAVING SUM(stats.goals) > 0
                ORDER BY goals DESC, p.id
                """, (row, index) -> new Scorer(row.getLong("id"), row.getString("name"),
                        row.getLong("goals"), row.getInt("current_goals"), row.getLong("scoring_wins")),
                fixtureId, clubId, from, to, fixtureId);
    }

    List<Long> scoringStreaks(long clubId, LocalDate date, long fixtureId, int length) {
        return jdbc.queryForList("""
                SELECT stats.player_id
                FROM (
                    SELECT f.id
                """ + MATCHES + """
                    ORDER BY f.scheduled_on DESC, f.id DESC LIMIT ?
                ) AS recent
                JOIN career_player_match_stats stats ON stats.fixture_id = recent.id
                WHERE stats.goals > 0
                GROUP BY stats.player_id
                HAVING COUNT(*) = ?
                """, Long.class, clubId, date, fixtureId, length, length);
    }

    record Scorer(long id, String name, long goals, int currentGoals, long scoringWins) {
        long previousGoals() {
            return goals - currentGoals;
        }
    }

    record Result(int scored, int conceded) {
        boolean won() {
            return scored > conceded;
        }
    }

    record Totals(long played, long goals, long wins, Integer bestWin, Integer worstLoss, Integer mostGoals) {
    }
}
