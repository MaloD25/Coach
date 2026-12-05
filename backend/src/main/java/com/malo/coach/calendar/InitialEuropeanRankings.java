package com.malo.coach.calendar;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

final class InitialEuropeanRankings {
    private static final String RESOURCE = "/catalog/european-rankings-2025.tsv";
    private static final String HEADER =
            "season\tacquired_on\tleague_source\tleague_source_id\trank\tclub_source\tclub_source_id";
    private static final Map<Key, Integer> LEAGUE_SIZES = Map.of(
            new Key("wikidata", "Q9448"), 20,
            new Key("api-football", "61"), 18,
            new Key("wikidata", "Q82595"), 18,
            new Key("api-football", "135"), 20,
            new Key("wikidata", "Q324867"), 20);

    private InitialEuropeanRankings() {
    }

    static Map<Key, List<Key>> load() {
        return read(InitialEuropeanRankings.class.getResourceAsStream(RESOURCE));
    }

    static Map<Key, List<Key>> read(InputStream source) {
        if (source == null) {
            throw invalid("fichier absent");
        }
        try (var reader = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            if (!HEADER.equals(reader.readLine())) {
                throw invalid("en-tête incorrect");
            }
            var rankings = new HashMap<Key, List<Key>>();
            var clubs = new HashSet<Key>();
            String line;
            while ((line = reader.readLine()) != null) {
                var fields = line.split("\t", -1);
                if (fields.length != 7 || !"2025".equals(fields[0])
                        || LocalDate.parse(fields[1]).isBefore(LocalDate.of(2026, 5, 29))) {
                    throw invalid("saison ou date de collecte incorrecte");
                }
                var league = new Key(fields[2], fields[3]);
                var club = new Key(fields[5], fields[6]);
                var orderedClubs = rankings.computeIfAbsent(league, ignored -> new ArrayList<>());
                if (!LEAGUE_SIZES.containsKey(league) || fields[5].isBlank() || fields[6].isBlank()
                        || !Integer.toString(orderedClubs.size() + 1).equals(fields[4]) || !clubs.add(club)) {
                    throw invalid("championnat, rang ou identité de club incorrect");
                }
                orderedClubs.add(club);
            }
            for (var league : LEAGUE_SIZES.entrySet()) {
                if (rankings.getOrDefault(league.getKey(), List.of()).size() != league.getValue()) {
                    throw invalid("classement incomplet pour " + league.getKey().id());
                }
            }
            rankings.replaceAll((league, orderedClubs) -> List.copyOf(orderedClubs));
            return Map.copyOf(rankings);
        } catch (IOException | DateTimeParseException ex) {
            throw new IllegalStateException("Impossible de lire la référence européenne 2025-2026.", ex);
        }
    }

    private static IllegalStateException invalid(String reason) {
        return new IllegalStateException("Référence européenne 2025-2026 invalide : " + reason + ".");
    }

    record Key(String source, String id) {
    }
}
