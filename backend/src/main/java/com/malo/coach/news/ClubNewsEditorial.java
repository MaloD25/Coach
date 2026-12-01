package com.malo.coach.news;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.SplittableRandom;

import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;

final class ClubNewsEditorial {

    private static final Map<String, List<String>> TEXTS = load();
    private static final List<String> CHRONICLES = chronicleOrder();
    private static final int CHRONICLE_INTERVAL = 8;

    private ClubNewsEditorial() {
    }

    static <T> T choose(long seed, List<T> choices) {
        return choices.get(Math.floorMod(new SplittableRandom(seed + 75).nextLong(), choices.size()));
    }

    static String describe(String topic, long seed, Object... values) {
        return choose(seed ^ topic.hashCode(), TEXTS.get(topic)).formatted(values);
    }

    static boolean hasChronicle(long played) {
        return played > 0 && played % CHRONICLE_INTERVAL == 0;
    }

    static NewArticle chronicle(MatchContext match, long played) {
        long index = played / CHRONICLE_INTERVAL - 1;
        String text = CHRONICLES.get(Math.floorMod(index, CHRONICLES.size()));
        int separator = text.indexOf('|');
        return new NewArticle("match:" + match.fixtureId() + ":chronicle", match.date(), Category.FUN,
                text.substring(0, separator), "Chronique fictive de Coach. " + text.substring(separator + 1), null);
    }

    private static List<String> chronicleOrder() {
        var order = new ArrayList<>(TEXTS.get("fun"));
        Collections.shuffle(order, new Random(75));
        return List.copyOf(order);
    }

    private static Map<String, List<String>> load() {
        var texts = new HashMap<String, List<String>>();
        try (var reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(ClubNewsEditorial.class.getResourceAsStream("/news/editorial.txt")),
                StandardCharsets.UTF_8))) {
            List<String> section = null;
            for (String line; (line = reader.readLine()) != null;) {
                if (line.startsWith("[") && line.endsWith("]")) {
                    section = new ArrayList<>();
                    texts.put(line.substring(1, line.length() - 1), section);
                } else if (!line.isBlank()) {
                    Objects.requireNonNull(section).add(line);
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException("Impossible de lire les textes du journal.", error);
        }
        texts.replaceAll((key, entries) -> List.copyOf(entries));
        return Map.copyOf(texts);
    }
}
