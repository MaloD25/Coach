package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static com.malo.coach.calendar.InteractiveShootout.Direction.*;
import static com.malo.coach.calendar.InteractiveShootout.Outcome.*;
import static com.malo.coach.calendar.LiveMatchEngine.Role.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InteractiveShootoutTest {
    @Test
    void clampsRatingAdjustmentAndKeepsTheMissThreshold() {
        assertEquals(.55, InteractiveShootout.goalChance(true, 60, 60), 0.00001);
        assertEquals(.80, InteractiveShootout.goalChance(false, 60, 60), 0.00001);
        assertEquals(.575, InteractiveShootout.goalChance(true, 70, 60), 0.00001);
        assertEquals(.45, InteractiveShootout.goalChance(true, 0, 100), 0.00001);
        assertEquals(.90, InteractiveShootout.goalChance(false, 100, 0), 0.00001);
        for (boolean matched : new boolean[]{true, false}) {
            double threshold = InteractiveShootout.goalChance(matched, 60, 60);
            assertEquals(GOAL, InteractiveShootout.outcome(matched, 60, 60, Math.nextDown(threshold)));
            assertEquals(SAVED, InteractiveShootout.outcome(matched, 60, 60, threshold));
            assertEquals(SAVED, InteractiveShootout.outcome(matched, 60, 60, Math.nextDown(.92)));
            assertEquals(MISS, InteractiveShootout.outcome(matched, 60, 60, .92));
        }
    }

    @Test
    void acceptsEveryDirectionAndKeepsTheUsersRoleAndAnIdempotentReplay() {
        for (var direction : InteractiveShootout.Direction.values()) {
            var session = start();
            var random = draws(.70);
            when(random.nextInt(5)).thenReturn(direction.ordinal());
            assertEquals(InteractiveShootout.Choice.DIVE, session.view(false).nextKick().choice());
            assertEquals(List.of(), session.view(false).kicks());
            var played = session.submit(0, false, direction, random);
            var kick = played.kicks().getFirst();
            assertEquals(direction, kick.shot());
            assertEquals(direction, kick.dive());
            assertEquals(SAVED, kick.outcome());
            assertEquals(InteractiveShootout.Choice.SHOT, played.view(false).nextKick().choice());
            assertSame(played, played.submit(0, false, direction, random));
            assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                    () -> played.submit(0, false, direction == CENTER ? TOP_LEFT : CENTER, random));
            assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                    () -> played.submit(2, false, direction, random));
            verify(random).nextInt(5);
            verify(random).nextDouble();
        }
    }

    @Test
    void stopsEarlyAndOnlyDecidesSuddenDeathAfterBothKicks() {
        var early = play(start(), draws(0, .99, 0.0, .99, 0.0, .99), 6);
        assertTrue(early.complete());
        assertNull(early.view(true).nextKick());
        assertEquals(3, early.score().homeScored());
        assertThrows(CareerMatchSimulationService.MatchNotPlayableException.class,
                () -> early.submit(6, true, CENTER, draws(0)));

        var random = draws(0);
        var tied = play(start(), random, 10);
        assertFalse(tied.complete());
        var first = tied.submit(10, true, CENTER, random);
        assertFalse(first.complete());
        var decided = first.submit(11, true, CENTER, draws(.99));
        assertTrue(decided.complete());
        assertEquals(6, decided.score().homeScored());
        assertEquals(5, decided.score().awayScored());
    }

    @Test
    void equalizesAndSortsActivePlayersKeepingTheDesignatedKeeperAndRotating() {
        var home = lineup(10, 11, 99);
        var away = lineup(30, 8, 77);
        var session = InteractiveShootout.start(home, away);
        assertEquals(List.of(19L, 18L, 17L, 16L, 15L, 14L, 13L, 10L),
                session.home().stream().map(LiveMatchEngine.Player::id).toList());
        assertEquals(30, session.away().getLast().id());
        assertEquals(8, session.away().size());
        assertFalse(session.home().contains(home.bench().getFirst()));
        assertEquals(5, session.home().getLast().effectiveKeeperRating());
        var rotated = play(session, draws(0), 18);
        assertEquals(rotated.kicks().getFirst().takerId(), rotated.kicks().get(16).takerId());
        assertEquals(10, rotated.kicks().get(14).takerId());
        assertEquals(30, rotated.kicks().get(14).goalkeeperId());
    }

    @Test
    void excludesTheSentOffPlayerAndTheReplacedKeeper() {
        var engine = new LiveMatchEngine();
        var initial = new LiveMatchEngine.State(0, lineup(10, 9, 99), lineup(30, 9, 77), List.of());
        var changed = engine.substitute(initial, LiveMatchEngine.Side.HOME, 10, 99);
        var shootout = InteractiveShootout.start(changed.home().dismiss(18), changed.away());
        assertEquals(99, shootout.home().getLast().id());
        assertEquals(98, shootout.home().getLast().effectiveKeeperRating());
        assertTrue(shootout.home().stream().noneMatch(player -> player.id() == 10 || player.id() == 18));
        assertEquals(shootout.home().size(), shootout.away().size());
    }

    private static LiveMatchEngine.Lineup lineup(int firstId, int count, int benchId) {
        var starters = new ArrayList<LiveMatchEngine.Player>();
        starters.add(new LiveMatchEngine.Player(firstId, DEFENDER, 60));
        IntStream.range(1, count).forEach(i ->
                starters.add(new LiveMatchEngine.Player(firstId + i, MIDFIELDER, 49 + i)));
        // Keep the weakest field players out, even when they have the higher id.
        if (count == 11) starters.set(10, new LiveMatchEngine.Player(firstId + 10, MIDFIELDER, 20));
        return new LiveMatchEngine.Lineup(starters, List.of(new LiveMatchEngine.Player(benchId, GOALKEEPER, 98)),
                (long) firstId);
    }

    private static InteractiveShootout.Session start() {
        return InteractiveShootout.start(lineup(10, 8, 99), lineup(30, 8, 77));
    }

    private static InteractiveShootout.Session play(InteractiveShootout.Session session, RandomGenerator random, int count) {
        for (int i = 0; i < count; i++) session = session.submit(i, true, CENTER, random);
        return session;
    }

    private static RandomGenerator draws(double first, Double... remaining) {
        var random = mock(RandomGenerator.class);
        when(random.nextDouble()).thenReturn(first, remaining);
        return random;
    }
}
