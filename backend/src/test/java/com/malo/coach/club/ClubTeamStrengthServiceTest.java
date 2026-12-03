
package com.malo.coach.club;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClubTeamStrengthServiceTest {

    private static final String EMAIL = "manager@test.fr";

    private final ClubService clubs = mock(ClubService.class);

    private final ClubLineupService lineups =
            mock(ClubLineupService.class);

    private final ClubMatchConfigurationService configurations =
            mock(ClubMatchConfigurationService.class);

    private final ClubTeamStrengthService service =
            new ClubTeamStrengthService(
                    clubs,
                    lineups,
                    configurations);

    // Créer un effectif de 11 joueurs notés 90.
    private List<SquadPlayerResponse> squad() {

        var positions =
                LineupFormation.positionsFor(FormationCode.F433);

        return IntStream.range(0, 11)
                .mapToObj(index -> new SquadPlayerResponse(
                        100L + index,
                        "Joueur " + index,
                        positions.get(index),
                        (short) 90,
                        CardTier.GOAT))
                .toList();
    }

    // Créer un onze dont les joueurs occupent
    // les emplacements de 0 à 10.
    private List<LineupSlot> lineup() {

        return IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        100L + index))
                .toList();
    }

    private void givenClub(FormationCode formation) {

        when(lineups.getOrInitializeMyLineup(EMAIL))
                .thenReturn(lineup());

        when(configurations.getConfiguration(EMAIL))
                .thenReturn(
                        new ClubMatchConfigurationService.MatchConfiguration(
                                formation,
                                TacticCode.BALANCED));

        when(clubs.getMySquad(EMAIL))
                .thenReturn(Optional.of(squad()));
    }

    @Test
    void calculatesStrengthFromRealClubData() {

        givenClub(FormationCode.F433);

        var result = service.calculateForClub(EMAIL);

        assertEquals(90.0, result.averageRating(), 0.001);
        assertEquals(11, result.players().size());

        assertEquals(100L, result.players().get(0).playerId());
        assertEquals(110L, result.players().get(10).playerId());

        verify(lineups).getOrInitializeMyLineup(EMAIL);
        verify(configurations).getConfiguration(EMAIL);
        verify(clubs).getMySquad(EMAIL);
    }

    @Test
    void respectsFormationWithoutReplacingPlayers() {

        givenClub(FormationCode.F352);

        var result = service.calculateForClub(EMAIL);

        // Le premier emplacement est désormais BU.
        var firstPlayer = result.players().get(0);

        assertEquals(100L, firstPlayer.playerId());
        assertEquals("AG", firstPlayer.naturalPosition());
        assertEquals("BU", firstPlayer.assignedPosition());

        // Un AG naturellement noté 90 perd 3 points en BU.
        assertEquals(87, firstPlayer.effectiveRating());

        // La formation différente réduit la puissance.
        assertTrue(result.averageRating() < 90);

        // Aucune modification de composition.
        verify(lineups, never())
                .saveMyLineup(anyString(), anyList());
    }

    @Test
    void rejectsPlayerMissingFromSquad() {

        givenClub(FormationCode.F433);

        var invalidLineup = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        index == 0 ? 999L : 100L + index))
                .toList();

        when(lineups.getOrInitializeMyLineup(EMAIL))
                .thenReturn(invalidLineup);

        var exception = assertThrows(
                IllegalStateException.class,
                () -> service.calculateForClub(EMAIL));

        assertEquals(
                "Un titulaire n'appartient pas à l'effectif.",
                exception.getMessage());
    }

    @Test
    void rejectsMissingSquad() {

        givenClub(FormationCode.F433);

        when(clubs.getMySquad(EMAIL))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalStateException.class,
                () -> service.calculateForClub(EMAIL));
    }
}
