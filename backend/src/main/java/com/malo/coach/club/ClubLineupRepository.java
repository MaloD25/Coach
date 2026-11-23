
package com.malo.coach.club;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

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

    @Transactional
    public void replaceClubLineup(long clubId, List<LineupSlot> slots) {

        // Supprimer l'ancienne composition
        jdbc.update(
                "DELETE FROM club_lineup_slots WHERE club_id = ?",
                clubId);

        // Enregistrer les nouveaux emplacements
        jdbc.batchUpdate("""
                INSERT INTO club_lineup_slots (club_id, slot_index, player_id)
                VALUES (?, ?, ?)
                """,
                slots,
                11,
                (statement, slot) -> {
                    statement.setLong(1, clubId);
                    statement.setInt(2, slot.slotIndex());
                    statement.setLong(3, slot.playerId());
                });
    }

    public record LineupSlot(int slotIndex, long playerId) {
    }
}
