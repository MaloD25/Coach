package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class SportingRoundRepository {
    private final JdbcTemplate jdbc;

    SportingRoundRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Round> next(long season) {
        return jdbc.query("""
                WITH active AS (
                    SELECT id, code FROM career_competitions
                    WHERE season_id = ? AND calendar_enabled
                      AND code IN ('PILOT_LEAGUE', 'NATIONAL_CUP', 'CHAMPIONS_LEAGUE', 'EUROPA_LEAGUE')
                ), rounds AS (
                    SELECT a.id, a.code, f.round_no, MIN(f.scheduled_on) AS scheduled_on,
                        MIN(f.id) FILTER (WHERE f.home_goals IS NULL AND (h.player_controlled OR v.player_controlled))
                            AS player_match,
                        COUNT(*) FILTER (WHERE f.home_goals IS NULL) AS pending,
                        COUNT(*) AS fixtures, MIN(f.scheduled_on) = MAX(f.scheduled_on) AS consistent_date
                    FROM active a JOIN career_fixtures f ON f.competition_id = a.id
                    JOIN career_teams h ON h.id = f.home_team_id
                    JOIN career_teams v ON v.id = f.away_team_id
                    GROUP BY a.id, a.code, f.round_no
                ), reserved AS (
                    SELECT a.id, a.code, d.round_no, d.scheduled_on
                    FROM active a JOIN career_national_cup_dates d ON d.competition_id = a.id
                    UNION ALL
                    SELECT a.id, a.code, d.round_no, d.scheduled_on
                    FROM active a JOIN career_competition_matchdays d ON d.competition_id = a.id
                ), next_rounds AS (
                    SELECT id, code, round_no, scheduled_on, player_match, fixtures, TRUE AS materialized,
                        pending = fixtures AND consistent_date AS consistent
                    FROM rounds WHERE pending > 0
                    UNION ALL
                    SELECT r.id, r.code, r.round_no, r.scheduled_on, NULL, 0, FALSE, FALSE
                    FROM reserved r WHERE NOT EXISTS (
                        SELECT 1 FROM rounds f WHERE f.id = r.id AND f.round_no = r.round_no
                    )
                )
                SELECT * FROM next_rounds
                ORDER BY scheduled_on,
                    CASE WHEN NOT materialized THEN 0 WHEN player_match IS NOT NULL THEN 1 ELSE 2 END,
                    id, round_no
                LIMIT 1
                """, (row, index) -> new Round(row.getLong("id"), row.getString("code"), row.getInt("round_no"),
                row.getObject("scheduled_on", LocalDate.class), row.getObject("player_match", Long.class),
                row.getInt("fixtures"), row.getBoolean("materialized"), row.getBoolean("consistent")), season).stream().findFirst();
    }

    record Round(long competition, String code, int number, LocalDate date, Long playerMatch, int fixtures,
                 boolean materialized, boolean consistent) {
    }
}
