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
import java.util.Optional;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.Set;
import java.util.function.Supplier;

import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;

public final class ClubNewsEditorial {

    private static final Map<String, List<String>> TEXTS = load();
    private static final List<String> CHRONICLES = chronicleOrder();
    private static final int CHRONICLE_INTERVAL = 8;

    private ClubNewsEditorial() {
    }

    static <T> T choose(long seed, List<T> choices) {
        return choices.get(Math.floorMod(new SplittableRandom(seed + 75).nextLong(), choices.size()));
    }

    public static String describe(String topic, long seed, Object... values) {
        return choose(seed ^ topic.hashCode(), TEXTS.get(topic)).formatted(values);
    }

    static boolean hasChronicle(long played) {
        return played > 0 && played % CHRONICLE_INTERVAL == 0;
    }

    static NewArticle chronicle(MatchContext match, long played, ChronicleContext context,
            Supplier<Set<String>> published, Supplier<Optional<String>> rivalName) {
        long index = played / CHRONICLE_INTERVAL - 1;
        var used = published.get();
        int slot = Math.floorMod(index, CHRONICLES.size());
        String text = firstUnused(CHRONICLES, slot, used);
        if (text == null) {
            text = CHRONICLES.get(slot);
        }
        String topic = context.topic();
        boolean topical = false;
        if (topic != null) {
            var variants = TEXTS.get(topic);
            String candidate = firstUnused(variants, Math.floorMod(index, variants.size()), used);
            if (candidate != null) {
                text = candidate;
                topical = true;
            }
        }
        String template = text.substring(text.indexOf('|') + 1);
        boolean usesPlayer = template.contains("%8$s");
        String team = !topical && (usesPlayer || Math.floorMod(index, 3) == 1) ? context.opponent() : context.club();
        String player = usesPlayer ? rivalName.get().orElse("Un joueur du club") : "";
        String body = template.formatted(context.club(), context.stadium(), context.opponent(),
                context.losses(), context.wins(), context.scored(), context.conceded(), player, team, SportsFrench.atStadium(context.stadium()));
        return new NewArticle("match:" + match.fixtureId() + ":chronicle", match.date(), Category.FUN,
                team + " — " + title(text), body, null);
    }

    private static String firstUnused(List<String> variants, int first, Set<String> used) {
        for (int i = 0; i < variants.size(); i++) {
            String candidate = variants.get((first + i) % variants.size());
            String title = title(candidate);
            if (used.stream().noneMatch(previous -> previous.equals(title) || previous.endsWith(" — " + title))) {
                return candidate;
            }
        }
        return null;
    }

    private static String title(String template) {
        return template.substring(0, template.indexOf('|'));
    }

    record ChronicleContext(String club, String stadium, String opponent, int scored, int conceded,
            long wins, long losses) {
        String topic() {
            if (losses >= 6) {
                return "fun-losing-run";
            }
            if (wins >= 5) {
                return "fun-winning-run";
            }
            if (scored >= 4 && scored - conceded >= 3) {
                return "fun-big-win";
            }
            return null;
        }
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
