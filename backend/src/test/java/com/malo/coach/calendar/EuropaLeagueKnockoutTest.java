package com.malo.coach.calendar;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class EuropaLeagueKnockoutTest {
    @Test
    void completesAReproducibleDrawThroughTheNeutralFinal() {
        var participants = IntStream.rangeClosed(1, 16).mapToObj(id -> new CareerLeagueStanding(
                0, id, "Club " + id, id == 1, 0, 0, 0, 0, 0, 0, 0, 0, null)).toList();
        var draw = ChampionsLeagueKnockout.draw(participants, new Random(42));
        assertEquals(draw, ChampionsLeagueKnockout.draw(participants, new Random(42)));
        assertNotEquals(draw, ChampionsLeagueKnockout.draw(participants, new Random(43)));
        assertThrows(IllegalArgumentException.class,
                () -> ChampionsLeagueKnockout.draw(java.util.Collections.nCopies(16, participants.getFirst()), new Random(42)));

        var knockout = new ChampionsLeagueKnockout();
        var initial = knockout.build(draw, List.of());
        assertEquals(8, initial.ties().size());
        var seen = new HashSet<CareerLeagueStanding>();
        initial.ties().forEach(tie -> {
            var first = tie.matches().getFirst();
            var second = tie.matches().getLast();
            assertTrue(seen.add(first.home()));
            assertTrue(seen.add(first.away()));
            assertEquals(first.home(), second.away());
            assertEquals(first.away(), second.home());
        });
        assertEquals(new HashSet<>(participants), seen);

        var results = new ArrayList<ChampionsLeagueKnockout.OfficialResult>();
        var bracket = initial;
        for (int index = 0; index < 29; index++) {
            var match = bracket.ties().stream().flatMap(tie -> tie.nextMatch().stream()).findFirst().orElseThrow();
            results.add(new ChampionsLeagueKnockout.OfficialResult(match,
                    new MatchScoreSimulator.Score(match.key().leg() == 1 ? 2 : 0, 0), null, null));
            bracket = knockout.build(draw, results);
        }
        assertEquals(29, bracket.ties().stream().mapToInt(tie -> tie.matches().size()).sum());
        assertEquals(15, bracket.ties().stream().filter(tie -> tie.winner().isPresent()).count());
        var finalTie = bracket.ties().getLast();
        assertEquals(1, finalTie.matches().size());
        assertTrue(finalTie.matches().getFirst().neutralVenue());
        assertEquals(finalTie.winner().orElseThrow(), bracket.champion().orElseThrow());
        assertTrue(bracket.ties().stream().allMatch(tie -> tie.nextMatch().isEmpty()));
    }
}
