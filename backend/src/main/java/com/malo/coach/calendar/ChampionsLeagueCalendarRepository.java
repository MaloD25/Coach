package com.malo.coach.calendar;

import com.malo.coach.calendar.CareerOpponentRosterService.SnapshotPlayer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Repository
class ChampionsLeagueCalendarRepository {
    static final String CODE = "CHAMPIONS_LEAGUE";

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    ChampionsLeagueCalendarRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    Optional<Long> findCompetition(long seasonId) {
        return jdbc.queryForList("""
                SELECT id FROM career_competitions WHERE season_id = ? AND code = ?
                """, Long.class, seasonId, CODE).stream().findFirst();
    }

    Season season(long seasonId) {
        return jdbc.queryForObject("""
                SELECT s.starts_on, c.country, player.id AS player_team_id,
                       (SELECT p.id FROM career_seasons p WHERE p.club_id = s.club_id
                        AND p.starts_on < s.starts_on ORDER BY p.starts_on DESC LIMIT 1) AS previous_id,
                       EXISTS (SELECT 1 FROM career_seasons n WHERE n.club_id = s.club_id
                               AND n.starts_on > s.starts_on) AS superseded,
                       EXISTS (SELECT 1 FROM career_fixtures f WHERE f.season_id = s.id
                               AND f.home_goals IS NOT NULL) AS played
                FROM career_seasons s JOIN clubs c ON c.id = s.club_id
                JOIN career_teams player ON player.season_id = s.id AND player.player_controlled
                WHERE s.id = ?
                """, (row, index) -> new Season(row.getObject("starts_on", LocalDate.class),
                row.getString("country"), row.getLong("player_team_id"), row.getObject("previous_id", Long.class),
                row.getBoolean("superseded"), row.getBoolean("played")), seasonId);
    }

    Set<LocalDate> occupiedDates(long seasonId) {
        return Set.copyOf(jdbc.queryForList("""
                SELECT scheduled_on FROM career_fixtures WHERE season_id = ?
                UNION
                SELECT d.scheduled_on FROM career_competition_matchdays d
                JOIN career_competitions c ON c.id = d.competition_id WHERE c.season_id = ?
                """, LocalDate.class, seasonId, seasonId));
    }

    Map<Long, List<SnapshotPlayer>> existingSnapshots(long careerClubId, Collection<Long> clubIds) {
        if (clubIds.isEmpty()) return Map.of();
        return named.query("""
                SELECT real_club_id, id, catalog_player_id, player_name, natural_position, overall_rating
                FROM career_opponent_players
                WHERE career_club_id = :careerClubId AND real_club_id IN (:clubIds)
                """, Map.of("careerClubId", careerClubId, "clubIds", clubIds), rows -> {
            Map<Long, List<SnapshotPlayer>> snapshots = new HashMap<>();
            while (rows.next()) {
                snapshots.computeIfAbsent(rows.getLong("real_club_id"), ignored -> new ArrayList<>())
                        .add(new SnapshotPlayer(rows.getLong("id"), rows.getLong("catalog_player_id"),
                                rows.getString("player_name"), rows.getString("natural_position"),
                                rows.getShort("overall_rating")));
            }
            return snapshots;
        });
    }

    long insertCompetition(long seasonId) {
        return jdbc.queryForObject("""
                INSERT INTO career_competitions (season_id, code, name, calendar_enabled)
                VALUES (?, ?, 'Ligue des champions', FALSE) RETURNING id
                """, Long.class, seasonId, CODE);
    }

    void insertParticipants(long seasonId, long competitionId, List<Participant> participants) {
        jdbc.batchUpdate("""
                INSERT INTO career_competition_participants (season_id, competition_id, team_id, league_id)
                VALUES (?, ?, ?, ?)
                """, participants, participants.size(), (statement, participant) -> {
            statement.setLong(1, seasonId);
            statement.setLong(2, competitionId);
            statement.setLong(3, participant.teamId());
            statement.setLong(4, participant.leagueId());
        });
    }

    void insertMatchdays(long competitionId, List<Matchday> matchdays) {
        jdbc.batchUpdate("""
                INSERT INTO career_competition_matchdays (competition_id, round_no, phase, leg, scheduled_on)
                VALUES (?, ?, ?, ?, ?)
                """, matchdays, matchdays.size(), (statement, day) -> {
            statement.setLong(1, competitionId);
            statement.setInt(2, day.round());
            statement.setString(3, day.phase());
            statement.setInt(4, day.leg());
            statement.setObject(5, day.date());
        });
    }

    void insertLeagueFixtures(long seasonId, long competitionId, List<LeagueScheduleGenerator.Fixture> fixtures) {
        jdbc.batchUpdate("""
                INSERT INTO career_fixtures (season_id, competition_id, round_no, scheduled_on, home_team_id, away_team_id)
                SELECT ?, competition_id, round_no, scheduled_on, ?, ?
                FROM career_competition_matchdays WHERE competition_id = ? AND round_no = ?
                """, fixtures, fixtures.size(), (statement, fixture) -> {
            statement.setLong(1, seasonId);
            statement.setLong(2, fixture.homeTeamId());
            statement.setLong(3, fixture.awayTeamId());
            statement.setLong(4, competitionId);
            statement.setInt(5, fixture.round());
        });
    }

    Plan load(long competitionId) {
        var participants = jdbc.query("""
                SELECT p.team_id, p.league_id, t.real_club_id
                FROM career_competition_participants p JOIN career_teams t ON t.id = p.team_id
                WHERE p.competition_id = ? ORDER BY p.league_id, p.team_id
                """, (row, index) -> new Participant(row.getLong(1), row.getLong(2),
                row.getObject(3, Long.class)), competitionId);
        var matchdays = jdbc.query("""
                SELECT round_no, phase, leg, scheduled_on FROM career_competition_matchdays
                WHERE competition_id = ? ORDER BY round_no
                """, (row, index) -> new Matchday(row.getInt(1), row.getString(2), row.getInt(3),
                row.getObject(4, LocalDate.class)), competitionId);
        var fixtures = jdbc.query("""
                SELECT id, round_no, home_team_id, away_team_id FROM career_fixtures
                WHERE competition_id = ? ORDER BY round_no, id
                """, (row, index) -> new Fixture(row.getLong(1), row.getInt(2),
                row.getLong(3), row.getLong(4)), competitionId);
        return new Plan(competitionId, List.copyOf(participants), List.copyOf(matchdays), List.copyOf(fixtures));
    }

    record Season(LocalDate startsOn, String country, long playerTeamId, Long previousId,
                  boolean superseded, boolean played) {
    }

    record Participant(long teamId, long leagueId, Long realClubId) {
    }

    record Matchday(int round, String phase, int leg, LocalDate date) {
    }

    record Fixture(long id, int round, long homeTeamId, long awayTeamId) {
    }

    record Plan(long competitionId, List<Participant> participants, List<Matchday> matchdays, List<Fixture> fixtures) {
    }
}
