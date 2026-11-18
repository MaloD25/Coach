package com.malo.coach.calendar;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class CareerCalendarRepository {

    private static final String PLAYER_MATCHES_SQL = """
            SELECT f.id AS match_id,
                   c.code AS competition_code,
                   c.name AS competition_name,
                   f.round_no,
                   f.scheduled_on,
                   home.name AS home_team,
                   away.name AS away_team,
                   home.player_controlled AS player_at_home
            FROM career_fixtures f
            JOIN career_competitions c
              ON c.season_id = f.season_id AND c.id = f.competition_id
            JOIN career_teams home
              ON home.season_id = f.season_id AND home.id = f.home_team_id
            JOIN career_teams away
              ON away.season_id = f.season_id AND away.id = f.away_team_id
            WHERE f.season_id = ?
              AND (home.player_controlled OR away.player_controlled)
            """;

    private static final RowMapper<CareerMatch> MATCH_MAPPER = (row, index) ->
            new CareerMatch(
                    row.getLong("match_id"),
                    row.getString("competition_code"),
                    row.getString("competition_name"),
                    row.getInt("round_no"),
                    row.getObject("scheduled_on", LocalDate.class),
                    row.getString("home_team"),
                    row.getString("away_team"),
                    row.getBoolean("player_at_home"));

    private final JdbcTemplate jdbc;

    public CareerCalendarRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Long> findSeasonId(long clubId, LocalDate startsOn) {
        return jdbc.query("""
                SELECT id
                FROM career_seasons
                WHERE club_id = ? AND starts_on = ?
                """, (row, index) -> row.getLong("id"), clubId, startsOn)
                .stream()
                .findFirst();
    }

    Optional<CareerMatch> findFirstPlayerMatch(long seasonId) {
        return jdbc.query(PLAYER_MATCHES_SQL + """
                ORDER BY f.scheduled_on, f.id
                LIMIT 1
                """, MATCH_MAPPER, seasonId)
                .stream()
                .findFirst();
    }

    List<CareerMatch> findPlayerMatchesInMonth(long seasonId, YearMonth month) {
        return jdbc.query(PLAYER_MATCHES_SQL + """
                  AND f.scheduled_on >= ?
                  AND f.scheduled_on < ?
                ORDER BY f.scheduled_on, f.id
                """, MATCH_MAPPER,
                seasonId,
                month.atDay(1),
                month.plusMonths(1).atDay(1));
    }

    long insertSeason(long clubId, LocalDate startsOn) {
        return jdbc.queryForObject("""
                INSERT INTO career_seasons (club_id, starts_on)
                VALUES (?, ?)
                RETURNING id
                """, Long.class, clubId, startsOn);
    }

    long insertCompetition(long seasonId, String code, String name) {
        return jdbc.queryForObject("""
                INSERT INTO career_competitions (season_id, code, name)
                VALUES (?, ?, ?)
                RETURNING id
                """, Long.class, seasonId, code, name);
    }

    long insertTeam(long seasonId, String name, boolean playerControlled) {
        return jdbc.queryForObject("""
                INSERT INTO career_teams (season_id, name, player_controlled)
                VALUES (?, ?, ?)
                RETURNING id
                """, Long.class, seasonId, name, playerControlled);
    }

    void insertFixtures(
            long seasonId,
            long competitionId,
            LocalDate firstMatchDay,
            List<LeagueScheduleGenerator.Fixture> fixtures) {
        jdbc.batchUpdate("""
                INSERT INTO career_fixtures
                    (season_id, competition_id, round_no, scheduled_on, home_team_id, away_team_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """, fixtures, 100, (statement, fixture) -> {
            statement.setLong(1, seasonId);
            statement.setLong(2, competitionId);
            statement.setInt(3, fixture.round());
            statement.setObject(4, firstMatchDay.plusWeeks(fixture.round() - 1L));
            statement.setLong(5, fixture.homeTeamId());
            statement.setLong(6, fixture.awayTeamId());
        });
    }
}