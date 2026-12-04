package com.malo.coach.catalog.organization;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RealClubRosterRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public RealClubRosterRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<EligibleClub> findEligibleFirstDivisionClubs(Collection<String> countries) {
        return jdbc.query("""
                SELECT l.id AS league_id, l.name AS league_name, c.id AS club_id
                FROM leagues l JOIN real_clubs c ON c.league_id = l.id
                JOIN players p ON p.real_club_id = c.id
                WHERE l.division_level = 1 AND LOWER(l.country) IN (:countries)
                GROUP BY l.id, l.name, c.id
                HAVING COUNT(*) FILTER (WHERE p.position = 'G') >= 1
                   AND COUNT(*) FILTER (WHERE p.position <> 'G') >= 10
                ORDER BY l.id, c.id
                """, Map.of("countries", countries), (row, index) -> new EligibleClub(
                row.getLong("league_id"), row.getString("league_name"), row.getLong("club_id")));
    }

    public record EligibleClub(long leagueId, String leagueName, long clubId) {
    }

    public List<Roster> findByClubIds(Collection<Long> clubIds) {
        if (clubIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT c.id AS club_id, c.name AS club_name, c.league_id,
                       p.id AS player_id, p.name AS player_name, p.position, p.overall_rating
                FROM real_clubs c
                LEFT JOIN players p ON p.real_club_id = c.id
                WHERE c.id IN (:clubIds)
                ORDER BY c.id, p.overall_rating DESC, p.id
                """, Map.of("clubIds", clubIds), rows -> {
            Map<Long, RosterRows> rosters = new LinkedHashMap<>();
            while (rows.next()) {
                long clubId = rows.getLong("club_id");
                var roster = rosters.get(clubId);
                if (roster == null) {
                    roster = new RosterRows(rows.getString("club_name"), rows.getLong("league_id"), new ArrayList<>());
                    rosters.put(clubId, roster);
                }
                Long playerId = rows.getObject("player_id", Long.class);
                if (playerId != null) {
                    roster.players().add(new CatalogPlayer(playerId, rows.getString("player_name"),
                            rows.getString("position"), rows.getShort("overall_rating")));
                }
            }
            return rosters.entrySet().stream().map(entry -> new Roster(entry.getKey(), entry.getValue().name(),
                    entry.getValue().leagueId(), entry.getValue().players())).toList();
        });
    }

    private record RosterRows(String name, long leagueId, List<CatalogPlayer> players) {
    }

    public record CatalogPlayer(long catalogPlayerId, String name, String naturalPosition, short overallRating) {
    }

    public record Roster(long clubId, String clubName, long leagueId, List<CatalogPlayer> players) {
        public Roster {
            players = List.copyOf(players);
        }

        public boolean canFieldEleven() {
            long goalkeepers = players.stream().filter(player -> "G".equals(player.naturalPosition())).count();
            return goalkeepers >= 1 && players.size() - goalkeepers >= 10;
        }
    }
}
