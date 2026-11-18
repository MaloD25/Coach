package com.malo.coach.pack;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PackRecruitmentTest {

    private static final Set<Long> PACK = Set.of(101L, 102L, 103L, 104L, 105L);

    private final PackRecruitment recruitment = new PackRecruitment();

    @Test
    void keepsTwoCardsWithoutDeparturesWhenTwoPlacesAreFree() {
        var plan = recruitment.plan(PACK, squad(28), List.of(101L, 102L), List.of());

        assertEquals(List.of(101L, 102L), plan.recruitIds());
        assertEquals(List.of(), plan.departureIds());
        assertEquals(30, plan.finalSquadSize());
    }

    @Test
    void requiresExactlyOneDepartureForThreeRecruitsAtTwentyEight() {
        var recruits = List.of(101L, 102L, 103L);
        var squad = squad(28);

        assertThrows(IllegalStateException.class,
                () -> recruitment.plan(PACK, squad, recruits, List.of()));
        assertThrows(IllegalStateException.class,
                () -> recruitment.plan(PACK, squad, recruits, List.of(1L, 2L)));

        var plan = recruitment.plan(PACK, squad, recruits, List.of(1L));

        assertEquals(List.of(1L), plan.departureIds());
        assertEquals(30, plan.finalSquadSize());
    }

    @Test
    void requiresThreeDeparturesForThreeRecruitsAtFullCapacity() {
        var plan = recruitment.plan(
                PACK, squad(30), List.of(101L, 102L, 103L), List.of(1L, 2L, 3L));

        assertEquals(30, plan.finalSquadSize());
    }

    @Test
    void allowsKeepingNoCardsEvenWhenTheSquadIsFull() {
        var plan = recruitment.plan(PACK, squad(30), List.of(), List.of());

        assertEquals(30, plan.finalSquadSize());
    }

    @Test
    void rejectsPlayersWhoAreNotInThePackAndDuplicateChoices() {
        assertThrows(IllegalArgumentException.class,
                () -> recruitment.plan(PACK, squad(28), List.of(999L), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> recruitment.plan(PACK, squad(28), List.of(101L, 101L), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> recruitment.plan(PACK, squad(30), List.of(101L, 102L), List.of(1L, 1L)));
    }

    @Test
    void rejectsChoicesThatNoLongerMatchTheCurrentSquad() {
        assertThrows(IllegalStateException.class,
                () -> recruitment.plan(PACK, Set.of(101L), List.of(101L), List.of()));
        assertThrows(IllegalStateException.class,
                () -> recruitment.plan(PACK, squad(30), List.of(101L), List.of(999L)));
    }

    private static Set<Long> squad(int size) {
        return LongStream.rangeClosed(1, size)
                .boxed()
                .collect(Collectors.toUnmodifiableSet());
    }
}