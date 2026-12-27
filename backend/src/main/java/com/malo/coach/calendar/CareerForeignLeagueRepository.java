package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.malo.coach.calendar.CareerMatchPerformanceRepository.Performance;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class CareerForeignLeagueRepository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate inserts;
    private final CareerMatchPerformanceRepository matchPerformances;

    CareerForeignLeagueRepository(JdbcTemplate jdbc, CareerMatchPerformanceRepository matchPerformances) {
        this.jdbc = jdbc;
        this.inserts = new NamedParameterJdbcTemplate(jdbc);
        this.matchPerformances = matchPerformances;
    }

    @Transactional
    public void insert(long club, long season, long league, List<Result> results) {
        if (results.isEmpty()) {
            throw new IllegalArgumentException("Un championnat doit contenir au moins une rencontre.");
        }
        // The unique season/league key claims the whole batch. A conflicting or failed batch
        // rolls back without leaving a competition, scores or coverage behind.
        long competition = jdbc.queryForObject("""
                INSERT INTO career_competitions (season_id, code, name, calendar_enabled, foreign_league_id)
                SELECT s.id, 'FOREIGN_LEAGUE:' || l.id, l.name, FALSE, l.id
                FROM career_seasons s JOIN clubs owner ON owner.id = s.club_id
                CROSS JOIN leagues l
                WHERE s.club_id = ? AND s.id = ? AND l.id = ? AND l.id IS DISTINCT FROM owner.league_id
                RETURNING id
                """, Long.class, club, season, league);

        CareerMultiRowInsert.execute(inserts, """
                INSERT INTO career_fixtures (season_id, competition_id, round_no, scheduled_on,
                    home_team_id, away_team_id, home_goals, away_goals)
                VALUES :rows
                """, results.stream().map(result -> new Object[]{season, competition, result.round(), result.date(),
                        result.home().team(), result.away().team(), result.home().goals(), result.away().goals()}).toList());

        jdbc.update("""
                INSERT INTO career_competition_participants (season_id, competition_id, team_id, league_id)
                SELECT ?, ?, team_id, ?
                FROM (
                    SELECT home_team_id AS team_id FROM career_fixtures WHERE competition_id = ?
                    UNION
                    SELECT away_team_id FROM career_fixtures WHERE competition_id = ?
                ) participants
                """, season, competition, league, competition, competition);

        var ids = jdbc.query("""
                SELECT id, home_team_id, away_team_id FROM career_fixtures WHERE competition_id = ?
                """, rows -> {
            var fixtures = new HashMap<Pair, Long>();
            while (rows.next()) {
                fixtures.put(new Pair(rows.getLong(2), rows.getLong(3)), rows.getLong(1));
            }
            return fixtures;
        }, competition);

        var coverage = new ArrayList<Object[]>(results.size());
        for (var result : results) {
            long fixture = ids.get(new Pair(result.home().team(), result.away().team()));
            boolean homeCovered = covered(result.home());
            boolean awayCovered = covered(result.away());
            coverage.add(new Object[]{fixture, "FOREIGN", homeCovered && awayCovered});
        }
        CareerMultiRowInsert.execute(inserts, """
                INSERT INTO career_match_coverage (fixture_id, source, complete) VALUES :rows
                """, coverage);
        matchPerformances.insertRows(results.stream().flatMap(result -> {
            long fixture = ids.get(new Pair(result.home().team(), result.away().team()));
            return Stream.of(result.home(), result.away()).flatMap(side -> side.players().stream()
                    .map(player -> CareerMatchPerformanceRepository.row(fixture, side.team(), player)));
        }));
    }

    private static boolean covered(Side side) {
        if (!side.players().isEmpty() && side.players().stream().mapToLong(Performance::goals).sum() != side.goals()) {
            throw new IllegalArgumentException("Les buts individuels doivent correspondre au score officiel.");
        }
        return !side.players().isEmpty();
    }

    boolean exists(long club, long season, long league) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM career_competitions c JOIN career_seasons s ON s.id = c.season_id
                    WHERE s.club_id = ? AND s.id = ? AND c.foreign_league_id = ?
                )
                """, Boolean.class, club, season, league));
    }

    List<Long> findDivisions(long club, long season) {
        return jdbc.queryForList("""
                SELECT c.foreign_league_id FROM career_competitions c
                JOIN career_seasons s ON s.id = c.season_id
                WHERE s.club_id = ? AND s.id = ? AND c.foreign_league_id IS NOT NULL
                ORDER BY c.foreign_league_id
                """, Long.class, club, season);
    }

    Season season(long club, long season, boolean lock) {
        return jdbc.queryForObject("""
                SELECT s.starts_on, owner.country, owner.league_id, s.sporting_format
                FROM career_seasons s JOIN clubs owner ON owner.id = s.club_id
                WHERE s.club_id = ? AND s.id = ?
                """ + (lock ? " FOR UPDATE OF owner" : ""), (row, index) -> new Season(
                        row.getObject(1, LocalDate.class), row.getString(2), row.getObject(3, Long.class),
                        SportingSeasonFormat.valueOf(row.getString(4))), club, season);
    }

    Map<Long, ForeignLeagueTable.Club> findParticipants(long club, long season, long league) {
        return jdbc.query("""
                SELECT t.id, t.real_club_id, t.name FROM career_seasons s
                JOIN career_competitions c ON c.season_id = s.id
                JOIN career_competition_participants p ON p.competition_id = c.id
                JOIN career_teams t ON t.id = p.team_id
                WHERE s.club_id = ? AND s.id = ? AND c.foreign_league_id = ?
                """, rows -> {
            var participants = new HashMap<Long, ForeignLeagueTable.Club>();
            while (rows.next()) {
                participants.put(rows.getLong(1), new ForeignLeagueTable.Club(rows.getLong(2), rows.getString(3)));
            }
            return participants;
        }, club, season, league);
    }

    boolean hasCompletePerformances(long club, long season, long league) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT NOT EXISTS (
                    SELECT f.id FROM career_seasons s
                    JOIN career_competitions c ON c.season_id = s.id
                    JOIN career_fixtures f ON f.competition_id = c.id
                    LEFT JOIN career_match_performances p ON p.fixture_id = f.id
                    WHERE s.club_id = ? AND s.id = ? AND c.foreign_league_id = ?
                    GROUP BY f.id
                    HAVING COUNT(*) FILTER (WHERE p.team_id = f.home_team_id) <> 11
                        OR COUNT(*) FILTER (WHERE p.team_id = f.away_team_id) <> 11
                        OR SUM(p.goals) FILTER (WHERE p.team_id = f.home_team_id) <> f.home_goals
                        OR SUM(p.goals) FILTER (WHERE p.team_id = f.away_team_id) <> f.away_goals
                        OR NOT BOOL_AND(p.minutes = 90 AND p.saves IS NULL)
                )
                """, Boolean.class, club, season, league));
    }

    List<StoredResult> findResults(long club, long season, long league) {
        return jdbc.query("""
                SELECT f.id, f.round_no, f.scheduled_on, f.home_team_id, f.away_team_id,
                    f.home_goals, f.away_goals, cv.source, cv.complete
                FROM career_seasons s
                JOIN career_competitions c ON c.season_id = s.id
                JOIN career_fixtures f ON f.competition_id = c.id
                JOIN career_match_coverage cv ON cv.fixture_id = f.id
                WHERE s.club_id = ? AND s.id = ? AND c.foreign_league_id = ?
                ORDER BY f.round_no, f.id
                """, (row, index) -> new StoredResult(row.getLong(1), row.getInt(2),
                        row.getObject(3, LocalDate.class), row.getLong(4), row.getLong(5),
                        row.getInt(6), row.getInt(7), row.getString(8), row.getBoolean(9)), club, season, league);
    }

    List<StoredPerformance> findPerformances(long club, long season, long league) {
        return jdbc.query("""
                SELECT p.* FROM career_seasons s
                JOIN career_competitions c ON c.season_id = s.id
                JOIN career_fixtures f ON f.competition_id = c.id
                JOIN career_match_performances p ON p.fixture_id = f.id
                WHERE s.club_id = ? AND s.id = ? AND c.foreign_league_id = ?
                ORDER BY p.fixture_id, p.team_id, p.player_number
                """, (row, index) -> new StoredPerformance(row.getLong("fixture_id"), row.getLong("team_id"),
                        new Performance(row.getLong("player_number"), row.getString("player_name"),
                                row.getString("position"), row.getInt("minutes"), row.getInt("goals"),
                                row.getObject("saves", Integer.class))), club, season, league);
    }

    record Result(int round, LocalDate date, Side home, Side away) {
    }

    record Side(long team, int goals, List<Performance> players) {
    }

    record StoredResult(long fixture, int round, LocalDate date, long home, long away,
            int homeGoals, int awayGoals, String source, boolean complete) {
    }

    record StoredPerformance(long fixture, long team, Performance player) {
    }

    record Season(LocalDate start, String country, Long league, SportingSeasonFormat format) {
    }

    private record Pair(long home, long away) {
    }
}
