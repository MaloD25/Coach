package com.malo.coach.calendar;

import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NationalCupMatchResolverTest {

    private final NationalCupMatchResolver resolver = new NationalCupMatchResolver();

    @Test
    void qualifiesTheTeamWithMoreGoalsWithoutAShootout() {
        var homeWin = resolver.resolve(2, 1, scriptedRandom(false));
        var awayWin = resolver.resolve(0, 2, scriptedRandom(false));

        assertEquals(NationalCupMatchResolver.Side.HOME, homeWin.winner());
        assertEquals(2, homeWin.homeGoals());
        assertEquals(1, homeWin.awayGoals());
        assertNull(homeWin.shootout());

        assertEquals(NationalCupMatchResolver.Side.AWAY, awayWin.winner());
        assertNull(awayWin.shootout());
    }

    @Test
    void stopsTheShootoutWhenTheOpponentCannotCatchUp() {
        var result = resolver.resolve(1, 1,
                scriptedRandom(false, 0.1, 0.9, 0.1, 0.9, 0.1, 0.9));

        assertEquals(1, result.homeGoals());
        assertEquals(1, result.awayGoals());
        assertEquals(NationalCupMatchResolver.Side.HOME, result.winner());
        assertEquals(new NationalCupMatchResolver.PenaltyScore(3, 0), result.shootout());
    }

    @Test
    void decidesAnEqualShootoutInSuddenDeath() {
        var result = resolver.resolve(0, 0,
                scriptedRandom(false,
                        0.1, 0.1, 0.1, 0.1, 0.1,
                        0.1, 0.1, 0.1, 0.1, 0.1));

        assertEquals(0, result.homeGoals());
        assertEquals(0, result.awayGoals());
        assertEquals(NationalCupMatchResolver.Side.AWAY, result.winner());
        assertEquals(new NationalCupMatchResolver.PenaltyScore(5, 6), result.shootout());
    }

    @Test
    void rejectsNegativeScores() {
        assertThrows(IllegalArgumentException.class,
                () -> resolver.resolve(-1, 0, scriptedRandom(false)));

        assertThrows(IllegalArgumentException.class,
                () -> resolver.resolve(0, -1, scriptedRandom(false)));
    }

    private static Random scriptedRandom(boolean homeWinsSuddenDeath, double... kicks) {
        return new Random(0L) {
            private int index;

            @Override
            public double nextDouble() {
                if (index >= kicks.length) {
                    throw new AssertionError("Un tir supplémentaire a été simulé.");
                }

                return kicks[index++];
            }

            @Override
            public boolean nextBoolean() {
                return homeWinsSuddenDeath;
            }
        };
    }
}