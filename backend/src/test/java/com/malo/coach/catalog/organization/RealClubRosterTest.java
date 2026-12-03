package com.malo.coach.catalog.organization;

import com.malo.coach.catalog.organization.RealClubRosterRepository.CatalogPlayer;
import com.malo.coach.catalog.organization.RealClubRosterRepository.Roster;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RealClubRosterTest {

    @Test
    void requiresAGoalkeeperAndTenOutfieldPlayers() {
        var players = new ArrayList<>(IntStream.rangeClosed(1, 10)
                .mapToObj(id -> new CatalogPlayer(id, "Joueur " + id, "DC", (short) 65)).toList());
        assertFalse(new Roster(1, "Club", 1, players).canFieldEleven());
        players.add(new CatalogPlayer(11, "Gardien", "G", (short) 75));
        assertTrue(new Roster(1, "Club", 1, players).canFieldEleven());
        players.removeFirst();
        players.add(new CatalogPlayer(12, "Autre gardien", "G", (short) 70));
        assertFalse(new Roster(1, "Club", 1, players).canFieldEleven());
    }
}
