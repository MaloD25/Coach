
package com.malo.coach.club;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ClubLineupRepository {

    private final JdbcTemplate jdbc;

    public ClubLineupRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<LineupSlot> findByClubId(long clubId) {
        return jdbc.query("""
                SELECT slot_index, player_id
                FROM club_lineup_slots
                WHERE club_id = ?
                ORDER BY slot_index
                """,
                (row, index) -> new LineupSlot(
                        row.getInt("slot_index"),
                        row.getLong("player_id")),
                clubId);
    }

    public record LineupSlot(int slotIndex, long playerId) {
    }
}
