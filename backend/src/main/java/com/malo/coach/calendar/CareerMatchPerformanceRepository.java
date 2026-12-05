package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class CareerMatchPerformanceRepository {
    private final JdbcTemplate jdbc;

    CareerMatchPerformanceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Match findMatch(long fixtureId) {
        return findMatches(List.of(fixtureId)).getFirst();
    }

    List<Match> findMatches(List<Long> fixtureIds) {
        if (fixtureIds.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(", ", Collections.nCopies(fixtureIds.size(), "?"));
        var result = jdbc.query("""
                SELECT f.id, f.season_id, s.club_id, f.competition_id, c.code, f.round_no, f.scheduled_on,
                    h.id AS home_id, h.name AS home_name, h.player_controlled AS home_managed,
                    a.id AS away_id, a.name AS away_name, a.player_controlled AS away_managed,
                    f.home_goals, f.away_goals, f.home_penalties, f.away_penalties, f.home_extra_goals IS NOT NULL AS extra_time
                FROM career_fixtures f
                JOIN career_seasons s ON s.id = f.season_id
                JOIN career_competitions c ON c.id = f.competition_id
                JOIN career_teams h ON h.id = f.home_team_id
                JOIN career_teams a ON a.id = f.away_team_id
                WHERE f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
                  AND f.id IN (
                """ + placeholders + ") ORDER BY f.scheduled_on, f.id", (row, index) -> new Match(row.getLong("id"), row.getLong("season_id"), row.getLong("club_id"),
                        row.getLong("competition_id"), row.getString("code"), row.getInt("round_no"),
                        row.getObject("scheduled_on", LocalDate.class),
                        new Team(row.getLong("home_id"), row.getString("home_name"), row.getBoolean("home_managed"),
                                row.getInt("home_goals"), row.getObject("home_penalties", Integer.class)),
                        new Team(row.getLong("away_id"), row.getString("away_name"), row.getBoolean("away_managed"),
                                row.getInt("away_goals"), row.getObject("away_penalties", Integer.class)),
                        row.getBoolean("extra_time")),
                fixtureIds.toArray());
        if (result.size() != fixtureIds.size()) {
            throw new IllegalStateException("Résultat officiel indisponible pour le relevé.");
        }
        return result;
    }

    boolean insert(Match match, String source, List<Performance> home, List<Performance> away) {
        if (jdbc.update("""
                INSERT INTO career_match_coverage (fixture_id, source, complete)
                VALUES (?, ?, ?) ON CONFLICT DO NOTHING
                """, match.id(), source, !home.isEmpty() && !away.isEmpty()) == 0) {
            return false;
        }
        var rows = new ArrayList<Object[]>(home.size() + away.size());
        for (var item : home) {
            rows.add(row(match.id(), match.home().id(), item));
        }
        for (var item : away) {
            rows.add(row(match.id(), match.away().id(), item));
        }
        jdbc.batchUpdate("""
                INSERT INTO career_match_performances
                    (fixture_id, team_id, player_number, player_name, position, minutes, goals, saves)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, rows);
        return true;
    }

    private Object[] row(long fixture, long team, Performance item) {
        return new Object[]{fixture, team, item.number(), item.name(), item.position(), item.minutes(),
                item.goals(), item.saves()};
    }

    record Team(long id, String name, boolean managed, int goals, Integer penalties) {
    }

    record Match(long id, long season, long club, long competition, String code, int round,
            LocalDate date, Team home, Team away, boolean extraTime) {
        boolean isFinal() {
            return code.equals("NATIONAL_CUP") && round == 3;
        }
    }

    record Performance(long number, String name, String position, int minutes, int goals, Integer saves) {
    }
}
