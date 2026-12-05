package com.malo.coach.calendar;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InitialEuropeanRankingsTest {
    private static final String HEADER =
            "season\tacquired_on\tleague_source\tleague_source_id\trank\tclub_source\tclub_source_id\n";

    @Test
    void loadsAllFiveCompleteRankingsWithTheirCatalogueIdentities() {
        var rankings = InitialEuropeanRankings.load();
        assertEquals(5, rankings.size());
        assertEquals(96, rankings.values().stream().mapToInt(java.util.List::size).sum());
        var english = rankings.get(new InitialEuropeanRankings.Key("wikidata", "Q9448"));
        assertEquals(new InitialEuropeanRankings.Key("api-football", "42"), english.getFirst());
        assertEquals(new InitialEuropeanRankings.Key("wikidata", "Q50602"), english.get(1));
    }

    @Test
    void rejectsIncompleteOrDuplicateHistoricalData() {
        String first = "2025\t2026-12-05\twikidata\tQ9448\t1\tapi-football\t42\n";
        assertTrue(assertThrows(IllegalStateException.class, () -> read(HEADER + first))
                .getMessage().contains("incomplet"));
        String duplicate = "2025\t2026-12-05\twikidata\tQ9448\t2\tapi-football\t42\n";
        assertTrue(assertThrows(IllegalStateException.class, () -> read(HEADER + first + duplicate))
                .getMessage().contains("incorrect"));
    }

    private static void read(String data) {
        InitialEuropeanRankings.read(new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8)));
    }
}
