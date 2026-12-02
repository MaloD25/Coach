
package com.malo.coach.club;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClubLineupServiceTest {

    private static final String EMAIL = "manager@test.fr";
    private static final long CLUB_ID = 7L;

    private final ClubRepository clubs = mock(ClubRepository.class);
    private final ClubLineupRepository lineups = mock(ClubLineupRepository.class);
    private final ClubService squads = mock(ClubService.class);

    private final ClubLineupService service =
            new ClubLineupService(clubs, lineups, squads);

    // -------------------------------------------------------
    // OUTILS COMMUNS AUX TESTS
    // -------------------------------------------------------

    private void givenClub() {
        Club club = mock(Club.class);
        when(club.getId()).thenReturn(CLUB_ID);

        when(clubs.findByOwnerEmailForUpdate(EMAIL))
                .thenReturn(Optional.of(club));
    }

    private static List<LineupSlot> lineup(long firstPlayerId) {
        return IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index, firstPlayerId + index))
                .toList();
    }

    private static List<SquadPlayerResponse> startingPlayers() {
        return IntStream.range(0, 11)
                .mapToObj(index -> new SquadPlayerResponse(
                        100L + index,
                        "Joueur " + index,
                        LineupFormation.POSITIONS.get(index),
                        (short) 80,
                        CardTier.TITULAIRE))
                .toList();
    }

    private static List<SquadPlayerResponse> playersWithSecondGoalkeeper() {
        var players = new ArrayList<>(startingPlayers());

        players.add(new SquadPlayerResponse(
                111L,
                "Deuxieme gardien",
                "G",
                (short) 80,
                CardTier.TITULAIRE));

        return players;
    }

    private void givenSquad(List<SquadPlayerResponse> players) {
        when(squads.getMySquad(EMAIL))
                .thenReturn(Optional.of(players));

        when(clubs.findSquadPlayerIds(CLUB_ID))
                .thenReturn(players.stream()
                        .map(SquadPlayerResponse::id)
                        .collect(Collectors.toSet()));
    }

    // -------------------------------------------------------
    // VALIDATION DES COMPOSITIONS
    // -------------------------------------------------------

    @Test
    void shouldRejectIncompleteLineup() {

        var incomplete = List.of(new LineupSlot(0, 15L));

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(EMAIL, incomplete));

        verifyNoInteractions(lineups);
    }

    @Test
    void shouldRejectDuplicatePlayers() {

        var slots = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        index == 10 ? 100L : 100L + index))
                .toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(EMAIL, slots));

        verifyNoInteractions(lineups);
    }

    @Test
    void shouldRejectDuplicateSlots() {

        // Deux joueurs différents occupent l'emplacement 9.
        var slots = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index == 10 ? 9 : index,
                        100L + index))
                .toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(EMAIL, slots));

        verifyNoInteractions(lineups);
    }

    @Test
    void shouldRejectPlayerNotOwnedByClub() {

        givenClub();

        // Seulement dix joueurs appartiennent au club.
        var owned = IntStream.range(100, 110)
                .mapToObj(Long::valueOf)
                .collect(Collectors.toSet());

        when(clubs.findSquadPlayerIds(CLUB_ID))
                .thenReturn(owned);

        // Tentative d'enregistrer onze joueurs.
        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(EMAIL, lineup(100L)));

        verifyNoInteractions(lineups);
    }

    @Test
    void shouldRejectMissingClub() {

        when(clubs.findByOwnerEmailForUpdate(EMAIL))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(EMAIL, lineup(100L)));

        verifyNoInteractions(lineups);
    }

    @Test
    void shouldRejectOutfieldPlayerAsGoalkeeper() {

        givenClub();
        givenSquad(startingPlayers());

        // Inversion entre l'ailier 100 et le gardien 110.
        var invalid = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        index == 0 ? 110L
                                : index == 10 ? 100L
                                : 100L + index))
                .toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(EMAIL, invalid));

        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    @Test
    void shouldRejectGoalkeeperInOutfieldSlot() {

        givenClub();
        givenSquad(playersWithSecondGoalkeeper());

        // Le gardien 110 reste dans les cages,
        // mais le gardien 111 est placé en attaque.
        var invalid = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        index == 0 ? 111L : 100L + index))
                .toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.saveMyLineup(EMAIL, invalid));

        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    // -------------------------------------------------------
    // SAUVEGARDE D'UNE COMPOSITION VALIDE
    // -------------------------------------------------------

    @Test
    void shouldSaveValidLineup() {

        givenClub();
        givenSquad(startingPlayers());

        var slots = lineup(100L);

        service.saveMyLineup(EMAIL, slots);

        // Vérifier le verrouillage du club.
        verify(clubs).findByOwnerEmailForUpdate(EMAIL);

        // Vérifier la transmission au repository.
        verify(lineups).replaceClubLineup(CLUB_ID, slots);
    }

    @Test
    void shouldSaveGoalkeeperSwap() {

        givenClub();
        givenSquad(playersWithSecondGoalkeeper());

        // Le gardien 111 remplace le gardien 110.
        var slots = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        index == 10 ? 111L : 100L + index))
                .toList();

        service.saveMyLineup(EMAIL, slots);

        verify(clubs).findByOwnerEmailForUpdate(EMAIL);
        verify(lineups).replaceClubLineup(CLUB_ID, slots);
    }

    // -------------------------------------------------------
    // INITIALISATION DU ONZE
    // -------------------------------------------------------

    @Test
    void shouldInitializeMissingLineup() {

        givenClub();

        when(lineups.findByClubId(CLUB_ID))
                .thenReturn(List.of());

        when(squads.getMySquad(EMAIL))
                .thenReturn(Optional.of(startingPlayers()));

        when(clubs.findByOwnerEmailForUpdate(EMAIL).orElseThrow().getFormationCode())
                .thenReturn(FormationCode.F433);
        var result = service.getOrInitializeMyLineup(EMAIL);

        var expected = lineup(100L);

        assertEquals(expected, result);

        verify(lineups).replaceClubLineup(CLUB_ID, expected);
    }

    @Test
    void shouldReturnSavedLineupWithoutReinitializing() {

        givenClub();

        var saved = lineup(500L);

        when(lineups.findByClubId(CLUB_ID))
                .thenReturn(saved);

        var result = service.getOrInitializeMyLineup(EMAIL);

        assertEquals(saved, result);

        // Aucun recalcul de l'effectif.
        verifyNoInteractions(squads);

        // Aucune nouvelle écriture.
        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }

    @Test
    void shouldRejectPartiallySavedLineup() {

        givenClub();

        when(lineups.findByClubId(CLUB_ID))
                .thenReturn(List.of(
                        new LineupSlot(0, 500L)));

        assertThrows(IllegalStateException.class,
                () -> service.getOrInitializeMyLineup(EMAIL));

        verifyNoInteractions(squads);

        verify(lineups, never())
                .replaceClubLineup(anyLong(), anyList());
    }
}
