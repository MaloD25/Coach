
package com.malo.coach.club;

import com.malo.coach.catalog.player.Player;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClubLineupRepairServiceTest {

    private static final long CLUB_ID = 42L;

    private static final List<String> POSITIONS = List.of(
            "AG", "BU", "AD",
            "MC", "MDC", "MOC",
            "DG", "DC", "DC", "DD",
            "G");

    private final ClubRepository clubs =
            mock(ClubRepository.class);

    private final ClubLineupRepository lineups =
            mock(ClubLineupRepository.class);

    private final ClubLineupRepairService repair =
            new ClubLineupRepairService(clubs, lineups);

    @Test
    void replacesDepartedStarterAndPreservesOthers() {

        // Le titulaire 8 est parti.
        // Le joueur 13 est un DC disponible.
        givenSquad(1, 2, 3, 4, 5, 6, 7, 9, 10, 11, 12, 13);

        givenSavedLineupWithout(7);

        repair.repairAfterSquadChange(CLUB_ID);

        List<LineupSlot> expected = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        index == 7 ? 13L : index + 1L))
                .toList();

        verify(lineups).replaceClubLineup(CLUB_ID, expected);
    }

    @Test
    void replacesDepartedGoalkeeperWithAnotherGoalkeeper() {

        // Le gardien 11 a quitté le club.
        // Le gardien 12 est encore disponible.
        givenSquad(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 13);

        givenSavedLineupWithout(10);

        repair.repairAfterSquadChange(CLUB_ID);

        List<LineupSlot> expected = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        index == 10 ? 12L : index + 1L))
                .toList();

        verify(lineups).replaceClubLineup(CLUB_ID, expected);
    }

    @Test
    void refusesToRepairLineupWithoutGoalkeeper() {

        // Onze joueurs disponibles, mais aucun gardien.
        givenSquad(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 13);

        givenSavedLineupWithout(10);

        assertThrows(
                IllegalStateException.class,
                () -> repair.repairAfterSquadChange(CLUB_ID));

        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    @Test
    void doesNotModifyValidLineup() {

        givenSquad(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13);

        when(lineups.findByClubId(CLUB_ID))
                .thenReturn(defaultLineup());

        repair.repairAfterSquadChange(CLUB_ID);

        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    @Test
    void leavesUninitializedLineupForNormalInitialization() {

        when(lineups.findByClubId(CLUB_ID))
                .thenReturn(List.of());

        repair.repairAfterSquadChange(CLUB_ID);

        verifyNoInteractions(clubs);

        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    private void givenSavedLineupWithout(int missingIndex) {

        List<LineupSlot> slots = defaultLineup().stream()
                .filter(slot -> slot.slotIndex() != missingIndex)
                .toList();

        when(lineups.findByClubId(CLUB_ID))
                .thenReturn(slots);
    }

    private static List<LineupSlot> defaultLineup() {

        return IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        index + 1L))
                .toList();
    }

    private void givenSquad(int... ids) {

        Club club = mock(Club.class);
        when(club.getFormationCode()).thenReturn(FormationCode.F433);

        when(clubs.findById(CLUB_ID))
                .thenReturn(Optional.of(club));

        Set<Player> players = Arrays.stream(ids)
                .mapToObj(ClubLineupRepairServiceTest::player)
                .collect(Collectors.toSet());

        when(club.getSquadPlayers())
                .thenReturn(players);
    }

    private static Player player(int id) {

        Player player = mock(Player.class);

        String position = switch (id) {
            case 12 -> "G";
            case 13 -> "DC";
            case 14 -> "BU";
            default -> POSITIONS.get(id - 1);
        };

        when(player.getId()).thenReturn((long) id);
        when(player.getPosition()).thenReturn(position);
        when(player.getOverallRating()).thenReturn((short) 80);

        return player;
    }
}
