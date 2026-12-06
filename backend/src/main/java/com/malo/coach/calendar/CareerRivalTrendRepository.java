package com.malo.coach.calendar;

import java.util.List;

import com.malo.coach.calendar.CareerMatchPerformanceRepository.Match;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class CareerRivalTrendRepository {

    private final JdbcTemplate jdbc;

    CareerRivalTrendRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<Trend> findTrends(Match match) {
        return jdbc.query("""
                WITH teams AS (
                    SELECT t.id FROM career_teams t WHERE t.id IN (?, ?) AND NOT t.player_controlled
                ), fixtures AS (
                    SELECT t.id AS team_id, f.id, f.competition_id,
                        CASE WHEN t.id = f.home_team_id THEN f.away_goals ELSE f.home_goals END AS conceded,
                        ROW_NUMBER() OVER (PARTITION BY t.id ORDER BY f.scheduled_on DESC, f.id DESC) AS sequence
                    FROM teams t
                    JOIN career_fixtures f ON t.id IN (f.home_team_id, f.away_team_id)
                    WHERE f.season_id = ? AND NOT f.foreign_fixture AND (f.scheduled_on, f.id) <= (?, ?)
                      AND f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
                ), players AS (
                    SELECT p.*
                    FROM career_match_performances p
                    JOIN teams t ON t.id = p.team_id
                    WHERE p.fixture_id = ?
                      AND (p.goals > 0 OR (p.position = 'G' AND p.minutes >= 60))
                )
                SELECT player.team_id, player.player_number,
                    COALESCE(SUM(history.goals) FILTER (WHERE f.competition_id = ?), 0) AS total,
                    COALESCE(MIN(f.sequence) FILTER (WHERE COALESCE(history.goals, 0) = 0) - 1,
                        COUNT(*)) AS goals_run,
                    COALESCE(MIN(f.sequence) FILTER (
                        WHERE f.conceded <> 0 OR COALESCE(history.minutes, 0) < 60
                    ) - 1, COUNT(*)) AS clean_run
                FROM players player
                JOIN fixtures f ON f.team_id = player.team_id
                LEFT JOIN career_match_performances history ON history.fixture_id = f.id
                    AND history.team_id = player.team_id AND history.player_number = player.player_number
                GROUP BY player.team_id, player.player_number
                """, (row, index) -> new Trend(row.getLong("team_id"), row.getLong("player_number"),
                    row.getInt("total"), row.getInt("goals_run"), row.getInt("clean_run")),
                match.home().id(), match.away().id(), match.season(), match.date(), match.id(), match.id(),
                match.competition());
    }

    List<TeamRun> teamRuns(Match match) {
        return jdbc.query("""
                SELECT t.id,
                    COALESCE(MIN(r.sequence) FILTER (WHERE r.scored <= r.conceded) - 1, COUNT(*)) AS wins,
                    COALESCE(MIN(r.sequence) FILTER (WHERE r.scored < r.conceded) - 1, COUNT(*)) AS unbeaten,
                    COALESCE(MIN(r.sequence) FILTER (WHERE r.sequence > 1 AND r.scored <= r.conceded) - 2,
                        COUNT(*) - 1) AS previous_wins
                FROM career_teams t
                CROSS JOIN LATERAL (
                    SELECT CASE WHEN t.id = f.home_team_id THEN f.home_goals ELSE f.away_goals END AS scored,
                        CASE WHEN t.id = f.home_team_id THEN f.away_goals ELSE f.home_goals END AS conceded,
                        ROW_NUMBER() OVER (ORDER BY f.scheduled_on DESC, f.id DESC) AS sequence
                    FROM career_fixtures f
                    WHERE f.competition_id = ? AND t.id IN (f.home_team_id, f.away_team_id)
                      AND (f.scheduled_on, f.id) <= (?, ?)
                      AND f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
                    ORDER BY f.scheduled_on DESC, f.id DESC LIMIT 10
                ) r
                WHERE t.id IN (?, ?) AND NOT t.player_controlled
                GROUP BY t.id
                """, (row, index) -> new TeamRun(row.getLong("id"), row.getInt("wins"), row.getInt("unbeaten"), row.getInt("previous_wins")),
                match.competition(), match.date(), match.id(), match.home().id(), match.away().id());
    }

    record Trend(long team, long player, int competitionGoals, int scoringRun, int cleanRun) {
    }

    record TeamRun(long team, int wins, int unbeaten, int previousWins) {
    }
}
