package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.ClubLogoReference;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import com.malo.coach.catalog.player.CardTier;
import java.time.LocalDate;

@Repository
public class ClubHistoryRepository {

    private final JdbcTemplate jdbc;

    public ClubHistoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<SeasonTeam> findSeasonTeams(long clubId) {

        return jdbc.query("""
                SELECT
                    s.id AS season_id,
                    s.starts_on,
                    t.id AS team_id

                FROM career_seasons s

                JOIN career_teams t
                  ON t.season_id = s.id
                 AND t.player_controlled

                WHERE s.club_id = ?

                ORDER BY s.starts_on DESC, s.id DESC
                """,
                (row, index) -> new SeasonTeam(
                        row.getLong("season_id"),
                        row.getLong("team_id"),
                        row.getObject("starts_on", LocalDate.class)),
                clubId);
    }

    public Optional<TopScorer> findTopScorer(long clubId) {

        return queryScorers(clubId, true, List.of())
                .stream()
                .findFirst();
    }

    public List<TopScorer> findHistoricalScorers(long clubId) {

        return queryScorers(clubId, false, List.of());
    }

    public List<TopScorer> findHistoricalScorers(long clubId, List<Long> playerIds) {
        return playerIds.isEmpty() ? List.of() : queryScorers(clubId, false, playerIds);
    }

    private List<TopScorer> queryScorers(long clubId, boolean onlyFirst, List<Long> playerIds) {
        String playerFilter = playerIds.isEmpty() ? ""
                : " AND p.id IN (" + String.join(", ", Collections.nCopies(playerIds.size(), "?")) + ") ";
        var parameters = new ArrayList<Object>(playerIds.size() + 1);
        parameters.add(clubId);
        parameters.addAll(playerIds);
        String sql = """
                SELECT
                    p.id AS player_id,
                    p.name,
                    p.position,
                    p.overall_rating,
                    real.source, real.source_club_id,
                    SUM(stats.goals) AS total_goals

                FROM career_player_match_stats stats

                JOIN career_fixtures f
                  ON f.id = stats.fixture_id

                JOIN career_seasons s
                  ON s.id = f.season_id

                JOIN career_teams team
                  ON team.season_id = f.season_id
                 AND team.player_controlled
                 AND (
                     team.id = f.home_team_id
                     OR team.id = f.away_team_id
                 )

                JOIN players p
                  ON p.id = stats.player_id
                LEFT JOIN real_clubs real ON real.id = p.real_club_id

                WHERE s.club_id = ?
                  AND f.home_goals IS NOT NULL
                  AND f.away_goals IS NOT NULL
                """ + playerFilter + """
                GROUP BY
                    p.id,
                    p.name,
                    p.position,
                    p.overall_rating, real.id

                HAVING SUM(stats.goals) > 0

                ORDER BY
                    total_goals DESC,
                    p.name ASC,
                    p.id ASC
                """;

        if (onlyFirst) {
            sql += " LIMIT 1";
        }

        return jdbc.query(
                sql,
                (row, index) -> new TopScorer(
                        new HistoricalPlayer(
                                row.getLong("player_id"),
                                row.getString("name"),
                                row.getString("position"),
                                row.getInt("overall_rating"),
                                CardTier.fromRating(
                                        row.getInt("overall_rating")),
                                ClubLogoReference.from(row.getString("source"), row.getString("source_club_id"))),
                        row.getLong("total_goals")),
                parameters.toArray());
    }

    public record SeasonTeam(
            long seasonId,
            long teamId,
            LocalDate startsOn) {
    }

    public HistoryStats findHistoryStats(long clubId) {

        return jdbc.queryForObject("""
                WITH club_seasons AS (
                    SELECT id
                    FROM career_seasons
                    WHERE club_id = ?
                ),

                played_matches AS (
                    SELECT
                        CASE
                            WHEN team.id = f.home_team_id
                            THEN f.home_goals
                            ELSE f.away_goals
                        END AS goals_for,

                        CASE
                            WHEN team.id = f.home_team_id
                            THEN f.away_goals
                            ELSE f.home_goals
                        END AS goals_against

                    FROM career_fixtures f

                    JOIN club_seasons s
                      ON s.id = f.season_id

                    JOIN career_teams team
                      ON team.season_id = f.season_id
                     AND team.player_controlled
                     AND (
                         team.id = f.home_team_id
                         OR team.id = f.away_team_id
                     )

                    WHERE f.home_goals IS NOT NULL
                      AND f.away_goals IS NOT NULL
                )

                SELECT
                    (SELECT COUNT(*) FROM club_seasons)
                        AS seasons,

                    COUNT(*) FILTER (
                        WHERE goals_for > goals_against
                    ) AS wins,

                    COALESCE(SUM(goals_for), 0)
                        AS goals_for,

                    COALESCE(SUM(goals_against), 0)
                        AS goals_against

                FROM played_matches
                """,
                (row, index) -> new HistoryStats(
                        row.getLong("seasons"),
                        row.getLong("wins"),
                        row.getLong("goals_for"),
                        row.getLong("goals_against")),
                clubId);
    }

    public List<Boolean> findRecentMatchWins(long clubId) {

        return jdbc.query("""
                SELECT
                    CASE
                        WHEN team.id = f.home_team_id
                        THEN f.home_goals > f.away_goals
                        ELSE f.away_goals > f.home_goals
                    END AS won

                FROM career_fixtures f

                JOIN career_seasons s
                  ON s.id = f.season_id

                JOIN career_teams team
                  ON team.season_id = f.season_id
                 AND team.player_controlled
                 AND (
                     team.id = f.home_team_id
                     OR team.id = f.away_team_id
                 )

                WHERE s.club_id = ?
                  AND f.home_goals IS NOT NULL
                  AND f.away_goals IS NOT NULL

                ORDER BY f.scheduled_on DESC, f.id DESC

                LIMIT 11
                """,
                (row, index) -> row.getBoolean("won"),
                clubId);
    }

    public record HistoricalPlayer(
            long id,
            String name,
            String position,
            int overallRating,
            CardTier cardTier,
            Long clubLogoId) {
    }

    public record TopScorer(
            HistoricalPlayer player,
            long goals) {
    }

    public record HistoryStats(
            long seasons,
            long wins,
            long goalsFor,
            long goalsAgainst) {
    }
}