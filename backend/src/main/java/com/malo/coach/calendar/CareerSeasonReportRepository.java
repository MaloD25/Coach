
package com.malo.coach.calendar;

import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CareerSeasonReportRepository {

    private final JdbcTemplate jdbc;

    public CareerSeasonReportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<CupWinner> findCupWinner(long seasonId) {

        return jdbc.query("""
                SELECT
                    CASE
                        WHEN f.home_goals > f.away_goals
                          OR (
                              f.home_goals = f.away_goals
                              AND f.home_penalties > f.away_penalties
                          )
                        THEN home.id
                        ELSE away.id
                    END AS winner_id,

                    CASE
                        WHEN f.home_goals > f.away_goals
                          OR (
                              f.home_goals = f.away_goals
                              AND f.home_penalties > f.away_penalties
                          )
                        THEN home.name
                        ELSE away.name
                    END AS winner_name

                FROM career_fixtures f

                JOIN career_competitions c
                  ON c.id = f.competition_id
                 AND c.season_id = f.season_id

                JOIN career_teams home
                  ON home.id = f.home_team_id
                 AND home.season_id = f.season_id

                JOIN career_teams away
                  ON away.id = f.away_team_id
                 AND away.season_id = f.season_id

                WHERE f.season_id = ?
                  AND c.code = 'NATIONAL_CUP'
                  AND f.round_no = 3
                  AND f.cup_slot = 1
                  AND f.home_goals IS NOT NULL
                  AND f.away_goals IS NOT NULL
                """,
                (row, index) -> new CupWinner(
                        row.getLong("winner_id"),
                        row.getString("winner_name")),
                seasonId)
                .stream()
                .findFirst();
    }

    public int findPlayerLastCupRound(long seasonId) {

        return jdbc.queryForObject("""
                SELECT COALESCE(MAX(f.round_no), 0)

                FROM career_fixtures f

                JOIN career_competitions c
                  ON c.id = f.competition_id
                 AND c.season_id = f.season_id

                JOIN career_teams home
                  ON home.id = f.home_team_id
                 AND home.season_id = f.season_id

                JOIN career_teams away
                  ON away.id = f.away_team_id
                 AND away.season_id = f.season_id

                WHERE f.season_id = ?
                  AND c.code = 'NATIONAL_CUP'
                  AND (
                      home.player_controlled
                      OR away.player_controlled
                  )
                """,
                Integer.class,
                seasonId);
    }

    public record CupWinner(
            long teamId,
            String teamName) {
    }
}
