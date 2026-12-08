package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class CareerAwardRepository {
    private static final String FIXTURES = """
            FROM career_fixtures f
            WHERE f.season_id = ? AND NOT f.foreign_fixture AND (CAST(? AS bigint) IS NULL OR f.competition_id = ?)
              AND f.scheduled_on >= ? AND f.scheduled_on < ?
            """;

    private final JdbcTemplate jdbc;

    CareerAwardRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Period period(long season, Long competition, LocalDate from, LocalDate to) {
        return jdbc.queryForObject("""
                SELECT MAX(f.scheduled_on) AS last_date,
                    COALESCE(BOOL_AND(f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL), false) AS closed,
                    COALESCE(BOOL_AND(EXISTS (SELECT 1 FROM career_match_coverage c WHERE c.fixture_id = f.id AND c.complete)),
                        false) AS covered
                """ + FIXTURES, (row, index) -> new Period(row.getObject("last_date", LocalDate.class),
                    row.getBoolean("closed"), row.getBoolean("covered")), season, competition, competition, from, to);
    }

    List<Candidate> rankings(long season, Long competition, LocalDate from, LocalDate to,
            Long leagueChampion, Long cupWinner, boolean allCompetitions,
            int minimumAppearances, int minimumMinutes, boolean scorersOnly) {
        return jdbc.query("""
                WITH fixtures AS (
                    SELECT f.*
                """ + FIXTURES + """
                ), performances AS (
                    SELECT p.*, t.name AS team_name, c.code AS competition_code, f.scheduled_on,
                        CASE WHEN t.id = f.home_team_id THEN f.away_goals ELSE f.home_goals END AS conceded,
                        CASE WHEN t.id = f.home_team_id THEN f.home_goals ELSE f.away_goals END AS scored,
                        CASE WHEN ? AND c.code = 'NATIONAL_CUP' AND f.cup_slot = 1 AND f.round_no = (""" + NationalCupFormat.FINAL_ROUND_SQL + """
                        )
                            THEN 2 ELSE 1 END AS weight
                    FROM fixtures f
                    JOIN career_match_performances p ON p.fixture_id = f.id
                    JOIN career_teams t ON t.id = p.team_id
                    JOIN career_competitions c ON c.id = f.competition_id
                ), totals AS (
                    SELECT team_id, MAX(team_name) AS team_name, player_number,
                        (ARRAY_AGG(player_name ORDER BY scheduled_on DESC, fixture_id DESC))[1] AS player_name,
                        (ARRAY_AGG(position ORDER BY scheduled_on DESC, fixture_id DESC))[1] AS position,
                        COUNT(*) FILTER (WHERE minutes > 0) AS appearances,
                        SUM(minutes) AS minutes, SUM(goals) AS goals, SUM(saves) AS saves,
                        COALESCE(SUM(goals) FILTER (WHERE competition_code = 'NATIONAL_CUP'), 0) AS cup_goals,
                        COUNT(*) FILTER (WHERE competition_code = 'NATIONAL_CUP' AND minutes > 0) AS cup_appearances,
                        COUNT(*) FILTER (WHERE minutes >= 60 AND conceded = 0) AS clean_sheets,
                        SUM(weight * (
                            LEAST(goals, 3) * CASE
                                WHEN position = 'G' THEN 8 WHEN position IN ('DC', 'DG', 'DD') THEN 6
                                WHEN position IN ('MG', 'MDC', 'MC', 'MOC', 'MD') THEN 5 ELSE 4 END
                            + CASE WHEN minutes >= 60 AND conceded = 0 THEN CASE
                                WHEN position = 'G' THEN 5 WHEN position IN ('DC', 'DG', 'DD') THEN 4
                                WHEN position IN ('MG', 'MDC', 'MC', 'MOC', 'MD') THEN 2 ELSE 0 END ELSE 0 END
                            + CASE WHEN minutes >= 60 THEN
                                CASE WHEN scored > conceded THEN 2 WHEN scored = conceded THEN 1 ELSE 0 END
                            ELSE 0 END
                        ))
                        + CASE WHEN team_id = CAST(? AS bigint)
                            AND BOOL_OR(competition_code = 'PILOT_LEAGUE' AND minutes > 0) THEN 4 ELSE 0 END
                        + CASE WHEN team_id = CAST(? AS bigint)
                            AND BOOL_OR(competition_code = 'NATIONAL_CUP' AND minutes > 0) THEN 5 ELSE 0 END AS points
                    FROM performances
                    GROUP BY team_id, player_number
                    HAVING COUNT(*) FILTER (WHERE minutes > 0) >= ? AND SUM(minutes) >= ?
                )
                SELECT * FROM totals
                WHERE NOT ? OR goals > 0
                ORDER BY CASE WHEN ? THEN goals ELSE points END DESC, minutes DESC, appearances DESC,
                    team_id, player_number
                LIMIT 3
                """, (row, index) -> new Candidate(row.getLong("team_id"), row.getString("team_name"),
                        row.getLong("player_number"), row.getString("player_name"), row.getString("position"),
                        row.getInt("appearances"), row.getInt("goals"), row.getInt("clean_sheets"), row.getLong("points"),
                        row.getInt("cup_appearances"), row.getInt("cup_goals"), row.getObject("saves", Long.class)),
                season, competition, competition, from, to, allCompetitions, leagueChampion, cupWinner,
                minimumAppearances, minimumMinutes,
                scorersOnly, scorersOnly);
    }

    boolean hasBallonOr(long season) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM career_player_awards WHERE season_id = ? AND distinction = 'ballon-or')
                """, Boolean.class, season));
    }

    boolean insert(long season, String scope, String distinction, LocalDate period, LocalDate date, Candidate winner) {
        return insert(season, scope, distinction, period, date, winner, null);
    }

    boolean insert(long season, String scope, String distinction, LocalDate period, LocalDate date, Candidate winner,
            String snapshot) {
        return jdbc.update("""
                INSERT INTO career_player_awards (
                    season_id, scope, distinction, period_start, awarded_on, winner_team_id, winner_player_number,
                    winner_name, winner_team, winner_position, appearances, goals, clean_sheets, points, ballon_or_snapshot)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))
                ON CONFLICT DO NOTHING
                """, season, scope, distinction, period, date, winner.teamId(), winner.number(), winner.name(),
                winner.team(), winner.position(), winner.appearances(), winner.goals(), winner.cleanSheets(),
                winner.points(), snapshot) == 1;
    }

    record Period(LocalDate lastDate, boolean closed, boolean covered) {
    }

    record Candidate(long teamId, String team, long number, String name, String position,
            int appearances, int goals, int cleanSheets, long points, int cupAppearances, int cupGoals, Long saves) {
    }
}
