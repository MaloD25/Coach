
package com.malo.coach.club;

import java.util.List;

import org.junit.jupiter.api.Test;
import com.malo.coach.catalog.player.CardTier;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

class ClubLineupServiceTest {

    @Test
    void shouldRejectIncompleteLineup() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups, mock(ClubService.class));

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

        ClubLineupService service = new ClubLineupService(clubs, lineups, mock(ClubService.class));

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

        ClubLineupService service = new ClubLineupService(clubs, lineups, mock(ClubService.class));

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

        ClubService squads = mock(ClubService.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups, squads);
        Club club = mock(Club.class);
        when(club.getId()).thenReturn(7L);

        var players = IntStream.range(0, 11)
                .mapToObj(index -> new SquadPlayerResponse(
                        100L + index,
                        "Joueur " + index,
                        LineupFormation.POSITIONS.get(index),
                        (short) 80,
                        CardTier.TITULAIRE))
                .toList();

        when(squads.getMySquad("manager@test.fr"))
                .thenReturn(Optional.of(players));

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

    @Test
    void shouldInitializeMissingLineup() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);
        ClubService squads = mock(ClubService.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups, squads);

        Club club = mock(Club.class);
        when(club.getId()).thenReturn(7L);

        when(clubs.findByOwnerEmailForUpdate("manager@test.fr"))
                .thenReturn(Optional.of(club));

        // Le club ne possède pas encore de composition.
        when(lineups.findByClubId(7L))
                .thenReturn(List.of());

        // Préparer un effectif avec 11 joueurs aux bons postes.
        var players = IntStream.range(0, 11)
                .mapToObj(index -> new SquadPlayerResponse(
                        100L + index,
                        "Joueur " + index,
                        LineupFormation.POSITIONS.get(index),
                        (short) 80,
                        CardTier.TITULAIRE))
                .toList();

        when(squads.getMySquad("manager@test.fr"))
                .thenReturn(Optional.of(players));

        // Initialiser la composition.
        var result = service.getOrInitializeMyLineup(
                "manager@test.fr");

        var expected = IntStream.range(0, 11)
                .mapToObj(index -> new ClubLineupRepository.LineupSlot(
                        index, 100L + index))
                .toList();

        assertEquals(expected, result);

        // Vérifier que les 11 emplacements sont transmis au repository.
        verify(lineups).replaceClubLineup(7L, expected);
    }

    @Test
    void shouldReturnSavedLineupWithoutReinitializing() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);
        ClubService squads = mock(ClubService.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups, squads);

        String email = "manager@test.fr";

        Club club = mock(Club.class);
        when(club.getId()).thenReturn(7L);

        when(clubs.findByOwnerEmailForUpdate(email))
                .thenReturn(Optional.of(club));

        // Simuler une composition déjà enregistrée.
        var saved = IntStream.range(0, 11)
                .mapToObj(index -> new ClubLineupRepository.LineupSlot(
                        index, 500L + index))
                .toList();

        when(lineups.findByClubId(7L))
                .thenReturn(saved);

        // Récupérer la composition.
        var result = service.getOrInitializeMyLineup(email);

        // Les joueurs doivent être exactement les mêmes.
        assertEquals(saved, result);

        // Aucune nouvelle sélection automatique.
        verifyNoInteractions(squads);

        // Aucune modification en base.
        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    @Test
    void shouldRejectPartiallySavedLineup() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);
        ClubService squads = mock(ClubService.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups, squads);

        String email = "manager@test.fr";

        Club club = mock(Club.class);
        when(club.getId()).thenReturn(7L);

        when(clubs.findByOwnerEmailForUpdate(email))
                .thenReturn(Optional.of(club));

        // Simuler une composition incomplète.
        when(lineups.findByClubId(7L))
                .thenReturn(List.of(
                        new ClubLineupRepository.LineupSlot(0, 500L)));

        // Le service doit refuser cette composition.
        assertThrows(IllegalStateException.class,
                () -> service.getOrInitializeMyLineup(email));

        // Il ne doit pas recalculer ou écraser le onze.
        verifyNoInteractions(squads);

        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    @Test
    void shouldRejectOutfieldPlayerAsGoalkeeper() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);
        ClubService squads = mock(ClubService.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups, squads);

        String email = "manager@test.fr";

        Club club = mock(Club.class);
        when(club.getId()).thenReturn(7L);

        when(clubs.findByOwner_Email(email))
                .thenReturn(Optional.of(club));

        // Onze joueurs appartenant au club.
        var players = IntStream.range(0, 11)
                .mapToObj(index -> new SquadPlayerResponse(
                        100L + index,
                        "Joueur " + index,
                        LineupFormation.POSITIONS.get(index),
                        (short) 80,
                        CardTier.TITULAIRE))
                .toList();

        when(squads.getMySquad(email))
                .thenReturn(Optional.of(players));

        when(clubs.findSquadPlayerIds(7L))
                .thenReturn(players.stream()
                        .map(SquadPlayerResponse::id)
                        .collect(java.util.stream.Collectors.toSet()));

        // Inverser le gardien (110) et l'ailier gauche (100).
        var invalidLineup = IntStream.range(0, 11)
                .mapToObj(index -> new ClubLineupRepository.LineupSlot(
                        index,
                        index == 0 ? 110L
                                : index == 10 ? 100L
                                        : 100L + index))
                .toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(email, invalidLineup));

        // La composition incorrecte ne doit pas être enregistrée.
        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    @Test
    void shouldRejectGoalkeeperInOutfieldSlot() {

        ClubRepository clubs = mock(ClubRepository.class);
        ClubLineupRepository lineups = mock(ClubLineupRepository.class);
        ClubService squads = mock(ClubService.class);

        ClubLineupService service = new ClubLineupService(clubs, lineups, squads);

        String email = "manager@test.fr";

        Club club = mock(Club.class);
        when(club.getId()).thenReturn(7L);

        when(clubs.findByOwner_Email(email))
                .thenReturn(Optional.of(club));

        // 11 joueurs habituels + un deuxième gardien (111).
        var players = IntStream.rangeClosed(100, 111)
                .mapToObj(id -> new SquadPlayerResponse(
                        (long) id,
                        "Joueur " + id,
                        id == 111 ? "G"
                                : LineupFormation.POSITIONS.get(id - 100),
                        (short) 80,
                        CardTier.TITULAIRE))
                .toList();

        when(squads.getMySquad(email))
                .thenReturn(Optional.of(players));

        when(clubs.findSquadPlayerIds(7L))
                .thenReturn(players.stream()
                        .map(SquadPlayerResponse::id)
                        .collect(java.util.stream.Collectors.toSet()));

        // Le gardien 110 reste dans les cages.
        // Le deuxième gardien 111 occupe le poste AG.
        var invalidLineup = IntStream.range(0, 11)
                .mapToObj(index -> new ClubLineupRepository.LineupSlot(
                        index,
                        index == 0 ? 111L : 100L + index))
                .toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(email, invalidLineup));

        // Aucune composition invalide ne doit être sauvegardée.
        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

}
