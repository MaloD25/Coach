
package com.malo.coach.calendar;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public class CareerPlayerMatchStatsRepository {

    private final JdbcTemplate jdbc;

    public CareerPlayerMatchStatsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    int saveGoals(long fixtureId, long playerId, int goals) {

        if (fixtureId <= 0 || playerId <= 0 || goals <= 0) {
            throw new IllegalArgumentException(
                    "Les statistiques du joueur sont invalides.");
        }

        return jdbc.update("""
                INSERT INTO career_player_match_stats (
                    fixture_id,
                    player_id,
                    goals
                )
                VALUES (?, ?, ?)
                ON CONFLICT (fixture_id, player_id)
                DO NOTHING
                """,
                fixtureId,
                playerId,
                goals);
    }

    List<PlayerGoals> findSeasonTopScorers(long seasonId) {

        return jdbc.query("""
                SELECT
                    p.id AS player_id,
                    p.name AS player_name,
                    SUM(stats.goals) AS total_goals

                FROM career_player_match_stats stats

                JOIN career_fixtures f
                  ON f.id = stats.fixture_id

                JOIN players p
                  ON p.id = stats.player_id

                WHERE f.season_id = ?

                GROUP BY p.id, p.name

                ORDER BY total_goals DESC,
                         p.name ASC,
                         p.id ASC
                """,
                (row, index) -> new PlayerGoals(
                        row.getLong("player_id"),
                        row.getString("player_name"),
                        row.getLong("total_goals")),
                seasonId);
    }

    List<SimulatedGoalAllocator.Candidate> findClubStartingPlayers(
            long clubId) {

        return jdbc.query("""
                            SELECT
                p.id AS player_id,
                p.position,
                p.overall_rating

                            FROM club_lineup_slots lineup

                            JOIN players p
                              ON p.id = lineup.player_id

                            WHERE lineup.club_id = ?

                            ORDER BY lineup.slot_index
                            """,
                (row, index) -> new SimulatedGoalAllocator.Candidate(
                        row.getLong("player_id"),
                        row.getString("position"),
                        row.getInt("overall_rating")),
                clubId);
    }

    public List<PlayerGoals> findMatchScorers(long fixtureId) {

        return jdbc.query("""
                SELECT
                    p.id AS player_id,
                    p.name AS player_name,
                    stats.goals AS total_goals

                FROM career_player_match_stats stats

                JOIN players p
                  ON p.id = stats.player_id

                WHERE stats.fixture_id = ?

                ORDER BY stats.goals DESC,
                         p.name ASC,
                         p.id ASC
                """,
                (row, index) -> new PlayerGoals(
                        row.getLong("player_id"),
                        row.getString("player_name"),
                        row.getLong("total_goals")),
                fixtureId);
    }

    public record PlayerGoals(
            long playerId,
            String playerName,
            long goals) {
    }

}
