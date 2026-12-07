package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import java.util.stream.LongStream;
import java.util.stream.IntStream;
import java.util.HashSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NationalCupDrawTest {

    @ParameterizedTest
    @CsvSource({"18,14,2,17", "20,12,4,19"})
    void drawsExemptionsAndCompletesTheRoundOfSixteen(int teams, int exempt, int preliminary, int total) {
        var ids = LongStream.rangeClosed(1, teams).boxed().toList();
        var ranked = ids.reversed();
        var draw = generator.drawFull(ids, ranked, new Random(71));
        assertEquals(draw, generator.drawFull(ids.reversed(), ranked, new Random(71)));
        assertEquals(exempt, draw.format().exemptions());
        assertEquals(preliminary, draw.preliminaries().size());
        assertEquals(total, IntStream.rangeClosed(1, draw.format().rounds()).map(draw.format()::matches).sum());
        assertEquals(List.of(preliminary, 8, 4, 2, 1),
                IntStream.rangeClosed(1, draw.format().rounds()).map(draw.format()::matches).boxed().toList());
        assertEquals(Set.copyOf(ranked.subList(0, exempt)), new HashSet<>(draw.seeds().stream()
                .map(NationalCupDraw.Seed::teamId).filter(java.util.Objects::nonNull).toList()));
        assertEquals(Set.copyOf(ranked.subList(exempt, teams)), new HashSet<>(draw.preliminaries().stream()
                .flatMap(pair -> Stream.of(pair.home(), pair.away())).toList()));
        var winners = draw.preliminaries().stream().map(NationalCupDraw.Pair::away).toList();
        var roundOf16 = draw.seeds().stream().map(seed -> seed.resolve(winners)).toList();
        assertEquals(16, roundOf16.size());
        assertEquals(16, new HashSet<>(roundOf16).size());
        assertTrue(roundOf16.containsAll(winners));
    }

    @Test
    void rejectsDuplicateIneligibleAndMissingRankedTeams() {
        var ids = LongStream.rangeClosed(1, 18).boxed().toList();
        var invalid = new ArrayList<>(ids);
        invalid.set(0, 2L);
        assertThrows(IllegalArgumentException.class, () -> generator.drawFull(ids, invalid, new Random(1)));
        assertThrows(IllegalArgumentException.class, () -> generator.drawFull(invalid, ids, new Random(1)));
        invalid.set(0, 30L);
        assertThrows(IllegalArgumentException.class, () -> generator.drawFull(ids, invalid, new Random(1)));
        assertThrows(IllegalArgumentException.class, () -> generator.drawFull(ids, ids.subList(0, 17), new Random(1)));
    }

    private static final List<Long> TEAMS = List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L);
    private static final LocalDate SEPTEMBER_5 = LocalDate.of(2026, 9, 5);
    private static final LocalDate SEPTEMBER_9 = LocalDate.of(2026, 9, 9);
    private static final LocalDate SEPTEMBER_12 = LocalDate.of(2026, 9, 12);
    private static final LocalDate SEPTEMBER_16 = LocalDate.of(2026, 9, 16);

    private final NationalCupDraw generator = new NationalCupDraw();

    @Test
    void drawsFourQuarterFinalsWithEveryTeamExactlyOnce() {
        var fixtures = generator.draw(
                TEAMS,
                SEPTEMBER_5,
                SEPTEMBER_12,
                Set.of(SEPTEMBER_5, SEPTEMBER_12),
                new Random(42L));

        assertEquals(4, fixtures.size());
        assertEquals(List.of(1, 2, 3, 4),
                fixtures.stream().map(NationalCupDraw.QuarterFinal::slot).toList());

        var participants = fixtures.stream()
                .flatMap(fixture -> Stream.of(fixture.homeTeamId(), fixture.awayTeamId()))
                .toList();

        assertEquals(TEAMS.size(), participants.size());
        assertEquals(Set.copyOf(TEAMS), Set.copyOf(participants));
        assertTrue(fixtures.stream()
                .allMatch(fixture -> fixture.scheduledOn().equals(SEPTEMBER_9)));
    }

    @Test
    void producesTheSameDrawWithTheSameSeedWithoutChangingTheInputList() {
        var input = new ArrayList<>(TEAMS);

        var first = generator.draw(
                input, SEPTEMBER_5, SEPTEMBER_12, Set.of(), new Random(42L));

        var second = generator.draw(
                input, SEPTEMBER_5, SEPTEMBER_12, Set.of(), new Random(42L));

        assertEquals(first, second);
        assertEquals(TEAMS, input);
    }

    @Test
    void skipsAnOccupiedWednesdayAndUsesTheNextFreeOne() {
        var fixtures = generator.draw(
                TEAMS,
                SEPTEMBER_5,
                SEPTEMBER_16,
                Set.of(SEPTEMBER_9),
                new Random(42L));

        assertTrue(fixtures.stream()
                .allMatch(fixture -> fixture.scheduledOn().equals(SEPTEMBER_16)));
    }

    @Test
    void rejectsTheDrawWhenNoWednesdayIsAvailableInTheWindow() {
        assertThrows(IllegalArgumentException.class, () -> generator.draw(
                TEAMS,
                SEPTEMBER_5,
                SEPTEMBER_12,
                Set.of(SEPTEMBER_9),
                new Random(42L)));
    }

    @Test
    void rejectsInvalidParticipants() {
        assertThrows(IllegalArgumentException.class, () -> generator.draw(
                TEAMS.subList(0, 7),
                SEPTEMBER_5, SEPTEMBER_12, Set.of(), new Random(42L)));

        assertThrows(IllegalArgumentException.class, () -> generator.draw(
                List.of(1L, 1L, 3L, 4L, 5L, 6L, 7L, 8L),
                SEPTEMBER_5, SEPTEMBER_12, Set.of(), new Random(42L)));

        assertThrows(IllegalArgumentException.class, () -> generator.draw(
                List.of(0L, 2L, 3L, 4L, 5L, 6L, 7L, 8L),
                SEPTEMBER_5, SEPTEMBER_12, Set.of(), new Random(42L)));
    }
}