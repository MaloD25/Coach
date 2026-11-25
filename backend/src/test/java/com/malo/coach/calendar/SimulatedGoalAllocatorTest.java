
package com.malo.coach.calendar;

import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SimulatedGoalAllocatorTest {

        private final SimulatedGoalAllocator allocator = new SimulatedGoalAllocator();

        private final List<SimulatedGoalAllocator.Candidate> starters = List.of(
                        new SimulatedGoalAllocator.Candidate(10L, "BU", 90),
                        new SimulatedGoalAllocator.Candidate(20L, "MC", 75),
                        new SimulatedGoalAllocator.Candidate(30L, "G", 85));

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
                                new SimulatedGoalAllocator.Candidate(10L, "BU", 90),
                                new SimulatedGoalAllocator.Candidate(10L, "MC", 75));

                assertThrows(
                                IllegalArgumentException.class,
                                () -> allocator.allocate(
                                                duplicates, 2, new Random(42)));
        }

        @Test
        void higherRatedStrikerScoresMoreOften() {

                var attackers = List.of(
                                new SimulatedGoalAllocator.Candidate(
                                                1L, "BU", 90),
                                new SimulatedGoalAllocator.Candidate(
                                                2L, "BU", 70));

                // On attribue 10 000 buts entre deux attaquants.
                var result = allocator.allocate(
                                attackers,
                                10_000,
                                new Random(2026));

                int strongGoals = result.getOrDefault(1L, 0);
                int weakGoals = result.getOrDefault(2L, 0);

                assertEquals(10_000, strongGoals + weakGoals);

                assertTrue(
                                strongGoals > weakGoals,
                                "L'attaquant noté 90 doit marquer plus souvent.");

                assertTrue(
                                strongGoals > weakGoals * 1.25,
                                "L'écart entre les notes doit être significatif.");
        }

        @Test
        void rejectsInvalidPlayerRating() {

                assertThrows(
                                IllegalArgumentException.class,
                                () -> new SimulatedGoalAllocator.Candidate(
                                                1L, "BU", 110));

                assertThrows(
                                IllegalArgumentException.class,
                                () -> new SimulatedGoalAllocator.Candidate(
                                                1L, "BU", -5));
        }

}
