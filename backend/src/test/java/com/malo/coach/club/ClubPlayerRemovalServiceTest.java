
package com.malo.coach.club;

import com.malo.coach.catalog.player.Player;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClubPlayerRemovalServiceTest {

    private static final String EMAIL = "manager@test.fr";
    private static final long CLUB_ID = 7L;

    private final ClubRepository clubs = mock(ClubRepository.class);
    private final ClubLineupRepairService repair =
            mock(ClubLineupRepairService.class);
    private final Club club = mock(Club.class);

    private final ClubPlayerRemovalService service =
            new ClubPlayerRemovalService(clubs, repair);

    private static Player player(long id, String position) {
        Player player = mock(Player.class);
        when(player.getId()).thenReturn(id);
        when(player.getPosition()).thenReturn(position);
        when(player.isGoalkeeper()).thenCallRealMethod();
        return player;
    }

    private static List<Player> twelvePlayers() {
        return IntStream.rangeClosed(1, 12)
                .mapToObj(id ->
                        player(id, id == 11 ? "G" : "BU"))
                .toList();
    }

    private void givenSquad(List<Player> squad) {
        when(clubs.findByOwnerEmailForUpdate(EMAIL))
                .thenReturn(Optional.of(club));

        when(club.getId()).thenReturn(CLUB_ID);
        when(club.getSquadPlayers())
                .thenReturn(new HashSet<>(squad));
    }

    @Test
    void removesPlayerAndRepairsLineup() {
        givenSquad(twelvePlayers());

        service.removePlayer(EMAIL, 12L);

        verify(club).applyPackRecruitment(
                Set.of(12L), List.of());

        verify(clubs).flush();
        verify(repair).repairAfterSquadChange(CLUB_ID);
    }

    @Test
    void preventsRemovingLastGoalkeeper() {
        givenSquad(twelvePlayers());

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.removePlayer(EMAIL, 11L));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(club, never()).applyPackRecruitment(
                anySet(), anyList());
    }

    @Test
    void preventsSquadFromDroppingBelowEleven() {
        givenSquad(twelvePlayers().subList(0, 11));

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.removePlayer(EMAIL, 1L));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(clubs, never()).flush();
    }

    @Test
    void rejectsPlayerNotOwnedByClub() {
        givenSquad(twelvePlayers());

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.removePlayer(EMAIL, 999L));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verify(club, never()).applyPackRecruitment(
                anySet(), anyList());
    }

    @Test
    void rejectsMissingClub() {
        when(clubs.findByOwnerEmailForUpdate(EMAIL))
                .thenReturn(Optional.empty());

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.removePlayer(EMAIL, 12L));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());
    }

    @Test
    void rejectsRemovalWhenLineupCannotBeRepaired() {
        givenSquad(twelvePlayers());

        doThrow(new IllegalStateException(
                "Impossible de compléter le onze."))
                .when(repair)
                .repairAfterSquadChange(CLUB_ID);

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> service.removePlayer(EMAIL, 1L));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());
    }
}
