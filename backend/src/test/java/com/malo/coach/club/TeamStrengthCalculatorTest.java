
package com.malo.coach.club;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class TeamStrengthCalculatorTest {

    private List<TeamStrengthCalculator.Starter> standardEleven(
            int rating) {

        List<String> positions =
                LineupFormation.positionsFor(FormationCode.F433);

        return IntStream.range(0, 11)
                .mapToObj(index ->
                        new TeamStrengthCalculator.Starter(
                                index,
                                index + 1L,
                                positions.get(index),
                                rating))
                .toList();
    }

    @Test
    void calculatesAverageForCorrectlyPositionedPlayers() {

        var result = TeamStrengthCalculator.calculate(
                FormationCode.F433,
                standardEleven(90));

        assertEquals(90.0, result.averageRating(), 0.001);
        assertEquals(11, result.players().size());

        assertTrue(result.players().stream()
                .allMatch(player ->
                        player.effectiveRating() == 90));
    }

    @Test
    void calculatesLowerStrengthForWeakerPlayers() {

        var strong = TeamStrengthCalculator.calculate(
                FormationCode.F433,
                standardEleven(90));

        var weak = TeamStrengthCalculator.calculate(
                FormationCode.F433,
                standardEleven(70));

        assertEquals(90.0, strong.averageRating(), 0.001);
        assertEquals(70.0, weak.averageRating(), 0.001);

        assertTrue(
                strong.averageRating() > weak.averageRating());
    }

    @Test
    void appliesPositionPenaltyToTeamAverage() {

        List<TeamStrengthCalculator.Starter> starters =
                new ArrayList<>(standardEleven(90));

        // Le joueur de l'emplacement AG est naturellement AD.
        starters.set(0,
                new TeamStrengthCalculator.Starter(
                        0, 1L, "AD", 90));

        var result = TeamStrengthCalculator.calculate(
                FormationCode.F433,
                starters);

        assertEquals(88, result.players().get(0).effectiveRating());

        // Deux points perdus sur un total de 11 joueurs.
        assertEquals(
                89.81818,
                result.averageRating(),
                0.001);
    }

    @Test
    void changingFormationKeepsTheSamePlayers() {

        List<TeamStrengthCalculator.Starter> starters =
                standardEleven(90);

        var original = TeamStrengthCalculator.calculate(
                FormationCode.F433,
                starters);

        var changed = TeamStrengthCalculator.calculate(
                FormationCode.F352,
                starters);

        // Les 11 joueurs restent exactement les mêmes.
        assertEquals(
                original.players().stream()
                        .map(TeamStrengthCalculator.PlayerRating::playerId)
                        .toList(),
                changed.players().stream()
                        .map(TeamStrengthCalculator.PlayerRating::playerId)
                        .toList());

        // Mais certains joueurs sont maintenant hors poste.
        assertTrue(
                changed.averageRating()
                        < original.averageRating());
    }

    @Test
    void rejectsIncompleteLineup() {

        List<TeamStrengthCalculator.Starter> incomplete =
                standardEleven(90).subList(0, 10);

        assertThrows(
                IllegalArgumentException.class,
                () -> TeamStrengthCalculator.calculate(
                        FormationCode.F433,
                        incomplete));
    }

    @Test
    void rejectsDuplicatePlayer() {

        List<TeamStrengthCalculator.Starter> starters =
                new ArrayList<>(standardEleven(90));

        starters.set(1,
                new TeamStrengthCalculator.Starter(
                        1, 1L, "BU", 90));

        assertThrows(
                IllegalArgumentException.class,
                () -> TeamStrengthCalculator.calculate(
                        FormationCode.F433,
                        starters));
    }

    @Test
    void rejectsDuplicateSlot() {

        List<TeamStrengthCalculator.Starter> starters =
                new ArrayList<>(standardEleven(90));

        starters.set(1,
                new TeamStrengthCalculator.Starter(
                        0, 2L, "BU", 90));

        assertThrows(
                IllegalArgumentException.class,
                () -> TeamStrengthCalculator.calculate(
                        FormationCode.F433,
                        starters));
    }

    @Test
    void refusesGoalkeeperInOutfieldSlot() {

        List<TeamStrengthCalculator.Starter> starters =
                new ArrayList<>(standardEleven(90));

        starters.set(0,
                new TeamStrengthCalculator.Starter(
                        0, 1L, "G", 90));

        assertThrows(
                IllegalArgumentException.class,
                () -> TeamStrengthCalculator.calculate(
                        FormationCode.F433,
                        starters));
    }
}
