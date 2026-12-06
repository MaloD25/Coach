package com.malo.coach.calendar;

import static com.malo.coach.calendar.InternationalBallonOr.Competition.CHAMPIONS;
import static com.malo.coach.calendar.InternationalBallonOr.Competition.CUP;
import static com.malo.coach.calendar.InternationalBallonOr.Competition.EUROPA;
import static com.malo.coach.calendar.InternationalBallonOr.Competition.LEAGUE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import com.malo.coach.calendar.InternationalBallonOr.Competition;
import com.malo.coach.calendar.InternationalBallonOr.Family;
import com.malo.coach.calendar.InternationalBallonOr.Totals;
import org.junit.jupiter.api.Test;

class InternationalBallonOrTest {
    private static final double EPSILON = 1e-10;

    @Test
    void matchesPythonReferenceComponentsAndRankingForFourFamilies() {
        var attack = new Totals();
        add(attack, 1, LEAGUE, "BU", 20, 2, 1, 2);
        var striker = attack.entry(1, 11, "A", Map.of(1L, 2250), Map.of());
        check(striker.score(), 55, 12, 10, 0);

        var midfield = new Totals();
        add(midfield, 1, LEAGUE, "MC", 10, 1, 0, 1);
        add(midfield, 2, EUROPA, "MC", 10, 1, 1, 0);
        var midfielder = midfield.entry(2, 11, "B", Map.of(1L, 1125, 2L, 1125), Map.of());
        check(midfielder.score(), 41.94, 8.6, 10, 0);

        var defense = new Totals();
        add(defense, 1, LEAGUE, "DC", 10, 2, 0, 1);
        add(defense, 1, LEAGUE, "DC", 10, 1, 2, 0);
        var defender = defense.entry(3, 11, "C", Map.of(1L, 2250), Map.of());
        check(defender.score(), 41.96551724137932, 6, 10, 0);

        var keeper = new Totals();
        add(keeper, 1, LEAGUE, "G", 12, 1, 0, 0);
        add(keeper, 2, CHAMPIONS, "G", 8, 0, 0, 0);
        var goalkeeper = keeper.entry(4, 11, "D", Map.of(1L, 1125, 2L, 1125), Map.of(1L, LEAGUE, 2L, CHAMPIONS));
        check(goalkeeper.score(), 55, 10, 10, 17.142857142857142);
        assertEquals(List.of(goalkeeper, striker, midfielder, defender),
                InternationalBallonOr.rank(List.of(midfielder, striker, defender, goalkeeper)).stream()
                        .map(InternationalBallonOr.Ranked::entry).toList());
        assertEquals(92.14285714285714, goalkeeper.score().total(), EPSILON);
    }

    @Test
    void appliesThresholdsStoppageMinutesAndTheExactGoalkeeperScale() {
        assertFalse(InternationalBallonOr.eligible(1799, 20));
        assertFalse(InternationalBallonOr.eligible(1800, 19));
        assertTrue(InternationalBallonOr.eligible(1800, 20));
        assertFalse(InternationalBallonOr.trophyEligible(299, 1000));
        assertTrue(InternationalBallonOr.trophyEligible(300, 1000));
        assertFalse(InternationalBallonOr.trophyEligible(0, 0));
        check(InternationalBallonOr.score(Family.KEEPER, 0, 3.6, 20, 20, 1800, 4500, 0),
                55 * (.30 + .18 / .627), 4, 5, 0);
        check(InternationalBallonOr.score(Family.ATTACK, 200, -100, 1000, 1, 120, 120, 18), 55, 15, 10, 20);
        check(InternationalBallonOr.score(Family.ATTACK, 0, 0, 0, 0, 0, 0, 0), 0, 0, 0, 0);

        var player = new Totals();
        player.add(1, CUP, "Joueur", "MC", 36, 1, 1, 0, null);
        player.add(1, CUP, "Joueur", "BU", 36, 1, 1, 1, null);
        player.add(1, CUP, "Joueur", "G", 0, 1, 1, 0, null);
        var candidate = player.entry(1, 2, "A", Map.of(1L, 240), Map.of(1L, CUP));
        assertEquals("BU", candidate.position());
        assertEquals(2, candidate.appearances());
        assertEquals(0, candidate.cleanSheets());
        assertEquals(3.75, candidate.score().regularity(), EPSILON);
        assertEquals(40.0 / 14, candidate.score().trophies(), EPSILON);
        assertEquals(0, player.entry(1, 2, "A", Map.of(1L, 241), Map.of(1L, CUP)).score().trophies());
    }

    @Test
    void appliesEuropeanPrestigeAndStableIdentityTieBreak() {
        var domestic = new Totals();
        var european = new Totals();
        add(domestic, 1, LEAGUE, "BU", 20, 1, 1, 1);
        add(european, 2, CHAMPIONS, "BU", 20, 1, 1, 1);
        var first = domestic.entry(1, 3, "Même club", Map.of(1L, 1800), Map.of());
        var second = domestic.entry(2, 3, "Même club", Map.of(1L, 1800), Map.of());
        var best = european.entry(3, 3, "Autre club", Map.of(2L, 1800), Map.of());
        assertEquals(List.of(best, first, second),
                InternationalBallonOr.rank(List.of(second, best, first)).stream()
                        .map(InternationalBallonOr.Ranked::entry).toList());
    }

    private void add(Totals total, long id, Competition cup, String position, int matches, int scored,
            int conceded, int goals) {
        for (int match = 0; match < matches; match++) {
            total.add(id, cup, "Joueur", position, 90, scored, conceded, goals, null);
        }
    }

    private void check(InternationalBallonOr.Components score, double individual, double collective,
            double regularity, double trophies) {
        assertEquals(individual, score.individual(), EPSILON);
        assertEquals(collective, score.collective(), EPSILON);
        assertEquals(regularity, score.regularity(), EPSILON);
        assertEquals(trophies, score.trophies(), EPSILON);
    }
}
