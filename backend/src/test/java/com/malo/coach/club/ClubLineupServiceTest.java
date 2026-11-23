
package com.malo.coach.club;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

class ClubLineupServiceTest {

    @Test
    void shouldRejectIncompleteLineup() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups);

        var incompleteLineup = List.of(
                new ClubLineupRepository.LineupSlot(0, 15L));

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(
                        "manager@test.fr",
                        incompleteLineup));

        // Une composition invalide ne doit jamais être sauvegardée.
        verifyNoInteractions(lineups);
    }

    @Test
    void shouldRejectDuplicatePlayers() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups);

        // Créer 11 emplacements, mais utiliser deux fois le joueur 100.
        var slots = IntStream.range(0, 11)
                .mapToObj(index -> new ClubLineupRepository.LineupSlot(
                        index,
                        index == 10 ? 100L : 100L + index))
                .toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup("manager@test.fr", slots));

        verifyNoInteractions(lineups);
    }

    @Test
    void shouldRejectPlayerNotOwnedByClub() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups);

        Club club = mock(Club.class);

        when(club.getId()).thenReturn(7L);

        when(clubs.findByOwner_Email("manager@test.fr"))
                .thenReturn(Optional.of(club));

        // Le club possède les joueurs 100 à 109.
        Set<Long> ownedPlayers = IntStream.range(0, 10)
                .mapToObj(index -> 100L + index)
                .collect(java.util.stream.Collectors.toSet());

        when(clubs.findSquadPlayerIds(7L))
                .thenReturn(ownedPlayers);

        // On tente de titulariser 100 à 110, dont le joueur 110.
        var slots = IntStream.range(0, 11)
                .mapToObj(index -> new ClubLineupRepository.LineupSlot(
                        index, 100L + index))
                .toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup("manager@test.fr", slots));

        verifyNoInteractions(lineups);
    }

    @Test
    void shouldSaveValidLineup() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups);

        Club club = mock(Club.class);
        when(club.getId()).thenReturn(7L);

        when(clubs.findByOwner_Email("manager@test.fr"))
                .thenReturn(Optional.of(club));

        // Préparer 11 joueurs différents.
        var slots = IntStream.range(0, 11)
                .mapToObj(index -> new ClubLineupRepository.LineupSlot(
                        index, 100L + index))
                .toList();

        // Simuler un club possédant tous ces joueurs.
        when(clubs.findSquadPlayerIds(7L))
                .thenReturn(slots.stream()
                        .map(ClubLineupRepository.LineupSlot::playerId)
                        .collect(java.util.stream.Collectors.toSet()));

        // Demander l'enregistrement de la composition.
        service.saveMyLineup("manager@test.fr", slots);

        // Vérifier que le repository reçoit la bonne composition.
        verify(lineups).replaceClubLineup(7L, slots);
    }
}
