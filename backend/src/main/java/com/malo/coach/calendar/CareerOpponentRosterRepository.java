package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.ClubLogoReference;

import com.malo.coach.catalog.organization.RealClubRosterRepository.Roster;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
class CareerOpponentRosterRepository {

    private final NamedParameterJdbcTemplate jdbc;

    CareerOpponentRosterRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Long> lockCareerForSeason(long seasonId) {
        return jdbc.queryForList("""
                SELECT c.id FROM career_seasons s JOIN clubs c ON c.id = s.club_id
                WHERE s.id = :seasonId FOR UPDATE OF c
                """, Map.of("seasonId", seasonId), Long.class).stream().findFirst();
    }

    List<Long> findSnapshotClubIds(long careerClubId, Collection<Long> clubIds) {
        return jdbc.queryForList("""
                SELECT real_club_id FROM career_opponent_rosters
                WHERE career_club_id = :careerClubId AND real_club_id IN (:clubIds)
                """, Map.of("careerClubId", careerClubId, "clubIds", clubIds), Long.class);
    }

    void insertSnapshots(long careerClubId, List<Roster> rosters) {
        jdbc.batchUpdate("""
                INSERT INTO career_opponent_rosters (career_club_id, real_club_id, club_name)
                VALUES (:careerClubId, :realClubId, :name)
                """, rosters.stream().map(roster -> new MapSqlParameterSource()
                .addValue("careerClubId", careerClubId).addValue("realClubId", roster.clubId())
                .addValue("name", roster.clubName())).toArray(SqlParameterSource[]::new));
        jdbc.batchUpdate("""
                INSERT INTO career_opponent_players
                    (career_club_id, real_club_id, catalog_player_id, player_name, natural_position, overall_rating)
                VALUES (:careerClubId, :realClubId, :playerId, :name, :position, :rating)
                """, rosters.stream().flatMap(roster -> roster.players().stream().map(player -> new MapSqlParameterSource()
                .addValue("careerClubId", careerClubId).addValue("realClubId", roster.clubId())
                .addValue("playerId", player.catalogPlayerId()).addValue("name", player.name())
                .addValue("position", player.naturalPosition()).addValue("rating", player.overallRating())))
                .toArray(SqlParameterSource[]::new));
    }

    List<Long> attachTeams(long seasonId, long careerClubId, List<Long> clubIds) {
        var parameters = Map.of("seasonId", seasonId, "careerClubId", careerClubId, "clubIds", clubIds);
        jdbc.update("""
                INSERT INTO career_teams (season_id, name, opponent_career_club_id, real_club_id)
                SELECT :seasonId, club_name, career_club_id, real_club_id
                FROM career_opponent_rosters
                WHERE career_club_id = :careerClubId AND real_club_id IN (:clubIds)
                ORDER BY real_club_id
                ON CONFLICT (season_id, real_club_id) DO NOTHING
                """, parameters);
        Map<Long, Long> teamIds = jdbc.query("""
                SELECT real_club_id, id FROM career_teams
                WHERE season_id = :seasonId AND real_club_id IN (:clubIds)
                """, parameters, rows -> {
            Map<Long, Long> ids = new LinkedHashMap<>();
            while (rows.next()) {
                ids.put(rows.getLong("real_club_id"), rows.getLong("id"));
            }
            return ids;
        });
        return clubIds.stream().map(teamIds::get).toList();
    }

    Map<Long, List<CareerOpponentRosterService.SnapshotPlayer>> findPlayersByTeamIds(
            long careerClubId, Collection<Long> teamIds) {
        return jdbc.query("""
                SELECT t.id AS team_id, p.id, p.catalog_player_id, p.player_name, p.natural_position, p.overall_rating,
                       c.source, c.source_club_id
                FROM career_teams t
                JOIN career_opponent_players p ON p.career_club_id = t.opponent_career_club_id
                    AND p.real_club_id = t.real_club_id
                JOIN players catalog ON catalog.id = p.catalog_player_id
                LEFT JOIN real_clubs c ON c.id = catalog.real_club_id
                WHERE t.opponent_career_club_id = :careerClubId AND t.id IN (:teamIds)
                ORDER BY t.id, p.overall_rating DESC, p.catalog_player_id
                """, Map.of("careerClubId", careerClubId, "teamIds", teamIds), rows -> {
            Map<Long, List<CareerOpponentRosterService.SnapshotPlayer>> rosters = new LinkedHashMap<>();
            while (rows.next()) {
                rosters.computeIfAbsent(rows.getLong("team_id"), ignored -> new ArrayList<>())
                        .add(new CareerOpponentRosterService.SnapshotPlayer(rows.getLong("id"),
                                rows.getLong("catalog_player_id"), rows.getString("player_name"),
                                rows.getString("natural_position"), rows.getShort("overall_rating"),
                                ClubLogoReference.from(rows.getString("source"), rows.getString("source_club_id"))));
            }
            rosters.replaceAll((id, players) -> List.copyOf(players));
            return Collections.unmodifiableMap(rosters);
        });
    }
}
