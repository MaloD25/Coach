package com.malo.coach.calendar;

import com.malo.coach.calendar.MatchScoreSimulator.Score;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class EuropeanMatchRulesTest {
    @Test
    void fullNationalCupUsesExtraTimeBeforePenalties() {
        var rules = NationalCupFormat.fullMatchRules(NationalCupFormat.finalRound(true));
        assertTrue(rules.neutral());
        assertFalse(NationalCupFormat.fullMatchRules(1).neutral());
        var random = new Random(42);
        assertNull(rules.finish(new Score(2, 0), null, random).extraTime());
        assertThrows(IllegalStateException.class, () -> rules.finish(new Score(0, 0), null, random));
        var afterExtra = rules.finish(new Score(1, 1), new Score(0, 1), random);
        assertEquals(2, afterExtra.awayGoals());
        assertNull(afterExtra.shootout());
        var afterPenalties = rules.finish(new Score(1, 1), new Score(0, 0), random);
        assertEquals(1, afterPenalties.homeGoals());
        assertEquals(1, afterPenalties.awayGoals());
        assertNotEquals(afterPenalties.shootout().homeScored(), afterPenalties.shootout().awayScored());
    }

    @Test
    void returnUsesTheAggregateRatherThanTheScoreOfTheLeg() {
        var rules = new EuropeanMatchRules(false, true, 0, 1);
        assertFalse(rules.tied(new Score(1, 1)));
        assertNull(rules.finish(new Score(1, 1), null, new Random(42)).shootout());
        assertTrue(rules.tied(new Score(1, 0)));
        var afterExtra = rules.finish(new Score(1, 0), new Score(1, 0), new Random(42));
        assertEquals(2, afterExtra.homeGoals());
        assertEquals(0, afterExtra.awayGoals());
        assertNull(afterExtra.shootout());
        var afterPenalties = rules.finish(new Score(1, 0), new Score(0, 0), new Random(42));
        assertEquals(1, afterPenalties.homeGoals());
        assertEquals(0, afterPenalties.awayGoals());
        assertNotEquals(afterPenalties.shootout().homeScored(), afterPenalties.shootout().awayScored());
    }

    @Test
    void firstLegDoesNotUseExtraTimeAndNeutralExpectedGoalsAreSymmetric() {
        var firstLeg = new EuropeanMatchRules(false, false, 0, 0);
        assertFalse(firstLeg.tied(new Score(0, 0)));
        assertNull(firstLeg.finish(new Score(0, 0), null, new Random(42)).shootout());
        var simulator = new MatchScoreSimulator();
        var fixed = new Random() {
            @Override
            public double nextDouble() {
                return 0.28;
            }
        };
        assertEquals(new Score(1, 0), simulator.simulate(80, 80, fixed));
        var neutral = simulator.simulate(80, 80, fixed, true, 90);
        assertEquals(neutral.homeGoals(), neutral.awayGoals());
    }
}
