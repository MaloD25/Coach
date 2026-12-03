package com.malo.coach.calendar;

import com.malo.coach.calendar.CareerOpponentRosterService.SnapshotPlayer;
import com.malo.coach.club.DefaultLineupSelector;
import com.malo.coach.club.FormationCode;
import com.malo.coach.club.LineupFormation;
import com.malo.coach.club.SquadPlayerResponse;
import com.malo.coach.club.TeamStrengthCalculator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CareerOpponentLineupServiceTest {

    private final CareerOpponentLineupService service = new CareerOpponentLineupService();

    @Test
    void maximizesEffectiveRatingsEvenWhenAnExactStarterIsAvailable() {
        var players = naturalEleven(95);
        players.set(0, player(1, "AG", 100));
        players.set(1, player(2, "BU", 70));
        var secondWinger = player(12, "AG", 90);
        players.add(secondWinger);

        var lineup = service.select(players);
        var striker = lineup.starters().get(1);
        assertEquals(11, lineup.starters().stream().mapToLong(starter -> starter.player().snapshotPlayerId()).distinct().count());
        assertEquals(secondWinger, striker.player());
        assertEquals("AG", striker.player().naturalPosition());
        assertEquals("BU", striker.assignedPosition());
        assertEquals(90, striker.player().overallRating());
        assertEquals(87, striker.effectiveRating());
        assertEquals(1042.0 / 11, lineup.effectiveStrength(), 1e-9);
        assertEquals(1045.0 / 11, lineup.averageOriginalRating(), 1e-9);
        assertEquals(List.of(players.get(1)), lineup.substitutes());

        var ordered = players.stream().sorted(Comparator.comparingInt(SnapshotPlayer::overallRating).reversed())
                .map(player -> new SquadPlayerResponse(player.snapshotPlayerId(), player.name(),
                        player.naturalPosition(), player.overallRating(), null)).toList();
        var greedy = DefaultLineupSelector.select(ordered, FormationCode.F433).starters();
        var greedyRating = TeamStrengthCalculator.calculate(FormationCode.F433,
                IntStream.range(0, greedy.size()).mapToObj(index -> {
                    var player = greedy.get(index);
                    return new TeamStrengthCalculator.Starter(index, player.id(), player.position(), player.overallRating());
                }).toList());
        assertEquals(1025.0 / 11, greedyRating.averageRating(), 1e-9);
        assertTrue(lineup.effectiveStrength() > greedyRating.averageRating());
    }

    @Test
    void optimizesAssignmentsAcrossSeveralOpenPositions() {
        var players = naturalEleven(100);
        players.set(0, player(1, "BU", 60));
        players.set(1, player(2, "BU", 100));
        players.set(2, player(3, "AD", 60));
        // Les deux MOC peuvent échanger leurs places au centre et à gauche au même
        // coût de cinq points. Le MD peut jouer à droite sans malus.
        players.add(player(12, "MOC", 91));
        players.add(player(13, "MD", 94));

        var lineup = service.select(players);

        assertEquals(List.of(6L, 2L, 13L), lineup.starters().subList(0, 3).stream()
                .map(starter -> starter.player().snapshotPlayerId()).toList());
        assertEquals(12L, lineup.starters().get(5).player().snapshotPlayerId());
        assertEquals(1080.0 / 11, lineup.effectiveStrength(), 1e-9);
    }

    @Test
    void prefersCompatiblePositionsAtEqualEffectiveStrength() {
        var players = naturalEleven(95);
        players.set(1, player(100, "BU", 87));
        players.add(player(12, "AG", 90));
        assertEquals(100L, service.select(players).starters().get(1).player().snapshotPlayerId());
    }

    @Test
    void usesStableSnapshotIdsForEquivalentPositionsEvenWhenRosterOrderChanges() {
        var players = naturalEleven(95);
        players.set(0, new SnapshotPlayer(50, 1, "Ailier", "AG", (short) 95));
        players.add(new SnapshotPlayer(1, 50, "Milieu", "MG", (short) 95));

        var expected = service.select(players);
        assertEquals(1L, expected.starters().getFirst().player().snapshotPlayerId());
        assertEquals(50L, expected.starters().getFirst().player().catalogPlayerId());
        assertEquals("MG", expected.starters().getFirst().player().naturalPosition());
        assertEquals("AG", expected.starters().getFirst().assignedPosition());
        assertEquals(95, expected.starters().getFirst().effectiveRating());
        assertTrue(expected.starters().get(7).player().snapshotPlayerId() < expected.starters().get(8).player().snapshotPlayerId());
        var random = new Random(23);
        for (int attempt = 0; attempt < 8; attempt++) {
            Collections.shuffle(players, random);
            assertEquals(expected, service.select(players));
        }
    }

    @Test
    void reservesTheBestAvailableGoalkeeperAndCoversEachOutfieldFamily() {
        var players = naturalEleven(95);
        players.add(player(12, "G", 94));
        players.add(player(13, "G", 93));
        players.add(player(14, "DD", 60));
        players.add(player(15, "MC", 61));
        for (int id = 16; id <= 28; id++) {
            players.add(player(id, "BU", 69));
        }

        var lineup = service.select(players);
        var benchIds = lineup.substitutes().stream().map(SnapshotPlayer::snapshotPlayerId).toList();

        assertEquals("G", lineup.starters().getLast().player().naturalPosition());
        assertEquals(11L, lineup.starters().getLast().player().snapshotPlayerId());
        assertFalse(lineup.starters().subList(0, 10).stream().anyMatch(starter -> "G".equals(starter.player().naturalPosition())));
        assertEquals(List.of(12L, 14L, 15L, 16L, 17L, 18L, 19L, 20L, 21L, 22L, 23L), benchIds);
        assertTrue(lineup.starters().stream().noneMatch(starter -> benchIds.contains(starter.player().snapshotPlayerId())));
    }

    @Test
    void usesOnlyAvailableReservesWhenFewerThanTwentyTwoPlayersAreAvailable() {
        var players = naturalEleven(95);
        assertTrue(service.select(players).substitutes().isEmpty());
        players.add(player(12, "G", 90));
        players.add(player(13, "G", 80));
        players.add(player(14, "DC", 70));
        assertEquals(List.of(12L, 14L, 13L), service.select(players).substitutes().stream()
                .map(SnapshotPlayer::snapshotPlayerId).toList());
        players.removeIf(player -> player.snapshotPlayerId() == 12 || player.snapshotPlayerId() == 13);
        assertEquals(List.of(player(14, "DC", 70)), service.select(players).substitutes());
    }

    @Test
    void rejectsIncompleteElevensAndDuplicateSnapshotIds() {
        var players = naturalEleven(95);
        players.set(10, player(11, "DC", 95));
        assertThrows(IllegalArgumentException.class, () -> service.select(players));
        players.set(9, player(10, "G", 95));
        players.set(10, player(11, "G", 95));
        assertThrows(IllegalArgumentException.class, () -> service.select(players));
        players.set(9, player(1, "DD", 95));
        assertThrows(IllegalArgumentException.class, () -> service.select(players));
        assertThrows(IllegalArgumentException.class, () -> service.select(List.of()));
    }

    private static ArrayList<SnapshotPlayer> naturalEleven(int rating) {
        var slots = LineupFormation.positionsFor(FormationCode.F433);
        var players = new ArrayList<SnapshotPlayer>();
        for (int slot = 0; slot < slots.size(); slot++) {
            players.add(player(slot + 1, slots.get(slot), rating));
        }
        return players;
    }

    private static SnapshotPlayer player(long id, String position, int rating) {
        return new SnapshotPlayer(id, 100 + id, "Joueur " + id, position, (short) rating);
    }
}
