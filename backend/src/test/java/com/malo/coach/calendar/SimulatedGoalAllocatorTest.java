
package com.malo.coach.calendar;

import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SimulatedGoalAllocatorTest {

    private final SimulatedGoalAllocator allocator =
            new SimulatedGoalAllocator();

    private final List<SimulatedGoalAllocator.Candidate> starters =
            List.of(
                    new SimulatedGoalAllocator.Candidate(10L, "BU"),
                    new SimulatedGoalAllocator.Candidate(20L, "MC"),
                    new SimulatedGoalAllocator.Candidate(30L, "G")
            );

    @Test
    void distributesEveryGoalToAnEligiblePlayer() {

        var result = allocator.allocate(
                starters, 7, new Random(42));

        int total = result.values().stream()
                .mapToInt(Integer::intValue)
                .sum();

        assertEquals(7, total);

        assertTrue(Set.of(10L, 20L)
                .containsAll(result.keySet()));

        assertFalse(result.containsKey(30L));
    }

    @Test
    void returnsNoScorerForZeroGoals() {

        var result = allocator.allocate(
                starters, 0, new Random(42));

        assertTrue(result.isEmpty());
    }

    @Test
    void producesTheSameResultWithTheSameSeed() {

        var first = allocator.allocate(
                starters, 5, new Random(42));

        var second = allocator.allocate(
                starters, 5, new Random(42));

        assertEquals(first, second);
    }

    @Test
    void rejectsDuplicatePlayers() {

        var duplicates = List.of(
                new SimulatedGoalAllocator.Candidate(10L, "BU"),
                new SimulatedGoalAllocator.Candidate(10L, "MC")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> allocator.allocate(
                        duplicates, 2, new Random(42)));
    }
}
