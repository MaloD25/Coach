package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.malo.coach.calendar.LiveMatchEngine.EventType;
import com.malo.coach.calendar.LiveMatchEngine.Lineup;
import com.malo.coach.calendar.LiveMatchEngine.Player;
import com.malo.coach.calendar.LiveMatchEngine.Role;
import com.malo.coach.calendar.LiveMatchEngine.Side;

import static com.malo.coach.calendar.LiveMatchEngine.EventType;
import static com.malo.coach.calendar.LiveMatchEngine.Lineup;
import static com.malo.coach.calendar.LiveMatchEngine.Player;
import static com.malo.coach.calendar.LiveMatchEngine.Role;
import static com.malo.coach.calendar.LiveMatchEngine.Side;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveMatchEngineTest {

    private final LiveMatchEngine engine = new LiveMatchEngine();

    @Test
    void startsWithoutAResultAndStopsAtMinuteNinety() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        assertEquals(0, kickoff.minute());
        assertEquals(0, kickoff.homeGoals());
        assertEquals(0, kickoff.awayGoals());
        assertFalse(kickoff.finished());
        assertTrue(kickoff.events().isEmpty());

        var end = engine.advance(kickoff, Integer.MAX_VALUE, new Random(42));
        assertEquals(90, end.minute());
        assertTrue(end.finished());
        assertSame(end, engine.advance(end, 4, scriptedRandom()));
    }

    @Test
    void attributesAGoalToTheShooterAndASaveToTheOpposingKeeper() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        var firstTwo = engine.advance(kickoff, 2, scriptedRandom(0.01, 0.5, 0.01, 0.10));

        assertEquals(2, firstTwo.events().size());
        var save = firstTwo.events().get(0);
        assertEquals(1, save.minute());
        assertEquals(EventType.SAVE, save.type());
        assertEquals(Side.AWAY, save.side());
        assertEquals(101L, save.playerId());

        var goal = firstTwo.events().get(1);
        assertEquals(2, goal.minute());
        assertEquals(EventType.GOAL, goal.type());
        assertEquals(Side.HOME, goal.side());
        assertEquals(2L, goal.playerId());
        assertEquals(1, firstTwo.homeGoals());
        assertEquals(0, firstTwo.awayGoals());
    }

    @Test
    void attributesAnAwayGoalToTheAwayTeam() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        var played = engine.advance(kickoff, 1, scriptedRandom(0.10, 0.05));

        assertEquals(0, played.homeGoals());
        assertEquals(1, played.awayGoals());
        assertEquals(102L, played.events().getFirst().playerId());
    }

    @Test
    void aSubstitutionChangesTheNextChanceWithoutRewritingEarlierMinutes() {
        var kickoff = engine.start(lineup(0, 55), lineup(100, 75));
        var firstMinute = engine.advance(kickoff, 1, scriptedRandom(0.01, 0.5));
        var changed = engine.substitute(firstMinute, Side.HOME, 2, 12);

        assertEquals(1, changed.minute());
        assertEquals(firstMinute.events().getFirst(), changed.events().getFirst());
        assertEquals(12L, changed.home().starters().get(1).id());
        assertEquals(2L, firstMinute.home().starters().get(1).id());
        assertTrue(changed.home().bench().isEmpty());

        var replacement = changed.events().get(1);
        assertEquals(EventType.SUBSTITUTION, replacement.type());
        assertEquals(2L, replacement.playerId());
        assertEquals(Long.valueOf(12L), replacement.incomingPlayerId());

        // Avec le même tirage, le remplaçant à 90 marque, le titulaire à 55 non.
        var withoutChange = engine.advance(firstMinute, 1, scriptedRandom(0.01, 0.22));
        var withChange = engine.advance(changed, 1, scriptedRandom(0.01, 0.22));
        assertEquals(0, withoutChange.homeGoals());
        assertEquals(1, withChange.homeGoals());
        assertEquals(12L, withChange.events().getLast().playerId());
    }

    @Test
    void refusesAnInvalidReplacementAndRefusesChangesAtFullTime() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        assertThrows(IllegalArgumentException.class, () -> engine.substitute(kickoff, Side.HOME, 2, 3));
        assertThrows(IllegalArgumentException.class, () -> engine.substitute(kickoff, Side.HOME, 99, 12));

        var changed = engine.substitute(kickoff, Side.HOME, 2, 12);
        assertThrows(IllegalArgumentException.class, () -> engine.substitute(changed, Side.HOME, 12, 2));

        var end = engine.advance(kickoff, 90, new Random(42));
        assertThrows(IllegalStateException.class, () -> engine.substitute(end, Side.HOME, 2, 12));
    }

    @Test
    void producesTheSameMatchByAdvancingOneMinuteAtATimeOrToFullTime() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        var liveRandom = new Random(79);
        var incremental = kickoff;
        for (int i = 0; i < 90; i++) {
            incremental = engine.advance(incremental, 1, liveRandom);
        }

        var skipped = engine.advance(kickoff, 90, new Random(79));
        assertFalse(skipped.events().isEmpty());
        assertEquals(skipped, incremental);
    }

    @Test
    void refusesAnInvalidLineupOrANonPositiveStep() {
        var home = lineup(0, 75);
        var kickoff = engine.start(home, lineup(100, 75));
        assertThrows(IllegalArgumentException.class, () -> engine.advance(kickoff, 0, scriptedRandom()));
        assertThrows(IllegalArgumentException.class,
                () -> new Lineup(home.starters(), List.of(home.starters().getFirst())));
        assertThrows(IllegalArgumentException.class, () -> new Lineup(home.starters().subList(1, 11), List.of()));
    }

    @Test
    void aFieldPlayerCanKeepGoalButIsMoreLikelyToConcede() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        var normal = engine.advance(kickoff, 1, scriptedRandom(0.01, 0.30));
        assertEquals(EventType.SAVE, normal.events().getLast().type());

        var changed = engine.substitute(kickoff, Side.AWAY, 101, 112);
        assertEquals(112L, changed.away().goalkeeperId());

        var played = engine.advance(changed, 1, scriptedRandom(0.01, 0.30));
        assertEquals(EventType.GOAL, played.events().getLast().type());
        assertEquals(1, played.homeGoals());
    }

    @Test
    void limitsEachTeamToFiveSubstitutions() {
        var home = lineup(0, 75);
        var bench = new ArrayList<Player>();
        for (int id = 12; id <= 17; id++) {
            bench.add(new Player(id, Role.FORWARD, 75));
        }
        var state = engine.start(new Lineup(home.starters(), bench), lineup(100, 75));

        for (int i = 0; i < 5; i++) {
            state = engine.substitute(state, Side.HOME, 2 + i, 12 + i);
        }

        var atLimit = state;
        assertEquals(0, atLimit.substitutionsRemaining(Side.HOME));
        assertEquals(5, atLimit.substitutionsRemaining(Side.AWAY));
        assertThrows(IllegalArgumentException.class,
                () -> engine.substitute(atLimit, Side.HOME, 7, 17));
    }

    private static Lineup lineup(long offset, int forwardRating) {
        List<Player> starters = new ArrayList<>();
        starters.add(new Player(offset + 1, Role.GOALKEEPER, 75));
        starters.add(new Player(offset + 2, Role.FORWARD, forwardRating));
        for (int i = 3; i <= 11; i++) {
            starters.add(new Player(offset + i, i <= 6 ? Role.DEFENDER : Role.MIDFIELDER, 75));
        }
        return new Lineup(starters, List.of(new Player(offset + 12, Role.FORWARD, 90)));
    }

    private static Random scriptedRandom(double... draws) {
        var values = Arrays.copyOf(draws, draws.length);
        return new Random(0) {
            private int index;

            @Override
            public double nextDouble() {
                if (index >= values.length) {
                    throw new AssertionError("Un tirage supplémentaire a été effectué.");
                }
                return values[index++];
            }

            @Override
            public int nextInt(int bound) {
                assertTrue(bound > 0);
                return 0;
            }
        };
    }
}
