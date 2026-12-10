package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.malo.coach.catalog.organization.ClubLogoReference;
import com.malo.coach.club.LogoPalette;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class CareerMatchPerformanceRepository {
    static final int INSERT_BATCH_SIZE = 128;
    private static final String INSERT_PREFIX = """
            INSERT INTO career_match_performances
                (fixture_id, team_id, player_number, player_name, position, minutes, goals, saves)
            VALUES
            """;
    private static final String VALUE_ROW = "(?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String INSERT_FULL_BATCH = insertStatement(INSERT_BATCH_SIZE);
    private final JdbcTemplate jdbc;

    CareerMatchPerformanceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<CompetitionScorers> findScorers(long clubId, long seasonId, String code) {
        return jdbc.query("""
                WITH competition AS (
                    SELECT c.id, c.season_id, s.club_id
                    FROM career_competitions c
                    JOIN career_seasons s ON s.id = c.season_id
                    WHERE s.club_id = ? AND s.id = ? AND c.code = ? AND c.calendar_enabled
                ), played AS (
                    SELECT f.id, f.scheduled_on
                    FROM career_fixtures f
                    JOIN competition c ON c.id = f.competition_id AND c.season_id = f.season_id
                    WHERE f.home_goals IS NOT NULL AND f.away_goals IS NOT NULL
                ), coverage AS (
                    SELECT COUNT(*) AS played, COUNT(*) FILTER (WHERE cv.complete) AS covered
                    FROM played f LEFT JOIN career_match_coverage cv ON cv.fixture_id = f.id
                ), totals AS (
                    SELECT p.team_id, p.player_number, SUM(p.goals) AS goals,
                        COUNT(*) FILTER (WHERE p.minutes > 0) AS appearances,
                        (ARRAY_AGG(p.player_name ORDER BY f.scheduled_on DESC, f.id DESC))[1] AS player_name
                    FROM played f JOIN career_match_performances p ON p.fixture_id = f.id
                    GROUP BY p.team_id, p.player_number
                    HAVING SUM(p.goals) > 0
                ), ranked AS (
                    SELECT totals.*, RANK() OVER (ORDER BY goals DESC) AS position FROM totals
                )
                SELECT coverage.*, r.position, r.player_number, r.player_name, r.goals, r.appearances,
                    t.id AS team_id, t.name AS team_name, real.source, real.source_club_id,
                    owner.logo_id AS custom_logo_id, owner.logo_primary_color, owner.logo_secondary_color, owner.logo_detail_color,
                    CASE WHEN t.player_controlled THEN catalog.id ELSE snapshot.catalog_player_id END AS catalog_id
                FROM competition c CROSS JOIN coverage
                LEFT JOIN ranked r ON r.position <= 20
                LEFT JOIN career_teams t ON t.id = r.team_id
                LEFT JOIN clubs owner ON owner.id = c.club_id AND t.player_controlled
                LEFT JOIN real_clubs real ON real.id = t.real_club_id
                LEFT JOIN career_opponent_players snapshot ON snapshot.id = r.player_number
                    AND snapshot.career_club_id = t.opponent_career_club_id AND snapshot.real_club_id = t.real_club_id
                LEFT JOIN players catalog ON t.player_controlled AND catalog.id = r.player_number
                ORDER BY r.position, r.player_name COLLATE "C", t.id, r.player_number
                """, rows -> {
            if (!rows.next()) return Optional.empty();
            long played = rows.getLong("played");
            long covered = rows.getLong("covered");
            var scorers = new ArrayList<CompetitionScorers.Entry>();
            do {
                if (rows.getObject("position") == null) break;
                scorers.add(new CompetitionScorers.Entry(rows.getLong("position"), rows.getLong("player_number"),
                        rows.getString("player_name"), rows.getObject("catalog_id", Long.class),
                        rows.getLong("team_id"), rows.getString("team_name"), rows.getLong("goals"),
                        rows.getLong("appearances"),
                        ClubLogoReference.from(rows.getString("source"), rows.getString("source_club_id")),
                        rows.getString("custom_logo_id"), LogoPalette.fromStored(rows.getString("logo_primary_color"),
                                rows.getString("logo_secondary_color"), rows.getString("logo_detail_color"))));
            } while (rows.next());
            return Optional.of(new CompetitionScorers(seasonId, code, played, covered, played == covered,
                    List.copyOf(scorers)));
        }, clubId, seasonId, code);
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
                    f.home_goals, f.away_goals, f.home_penalties, f.away_penalties, f.home_extra_goals IS NOT NULL AS extra_time,
                    f.full_cup_team_count IS NOT NULL AS full_cup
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
                        row.getBoolean("extra_time"), row.getBoolean("full_cup")),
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
        insertRows(rows.stream());
        return true;
    }

    void insertRows(Stream<Object[]> rows) {
        var source = rows.iterator();
        var parameters = new ArrayList<Object>(INSERT_BATCH_SIZE * 8);
        while (source.hasNext()) {
            int count = 0;
            while (count < INSERT_BATCH_SIZE && source.hasNext()) {
                Collections.addAll(parameters, source.next());
                count++;
            }
            String sql = count == INSERT_BATCH_SIZE ? INSERT_FULL_BATCH : insertStatement(count);
            jdbc.update(sql, parameters.toArray());
            parameters.clear();
        }
    }

    private static String insertStatement(int count) {
        return INSERT_PREFIX + String.join(", ", Collections.nCopies(count, VALUE_ROW));
    }

    static Object[] row(long fixture, long team, Performance item) {
        return new Object[]{fixture, team, item.number(), item.name(), item.position(), item.minutes(),
                item.goals(), item.saves()};
    }

    record Team(long id, String name, boolean managed, int goals, Integer penalties) {
    }

    record Match(long id, long season, long club, long competition, String code, int round,
            LocalDate date, Team home, Team away, boolean extraTime, boolean fullNationalCup) {
        boolean isFinal() {
            return code.equals("NATIONAL_CUP") && round == NationalCupFormat.finalRound(fullNationalCup);
        }
    }

    record Performance(long number, String name, String position, int minutes, int goals, Integer saves) {
    }
}
