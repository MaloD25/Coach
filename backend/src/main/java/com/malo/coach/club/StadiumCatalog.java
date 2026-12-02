package com.malo.coach.club;

import java.util.List;

public final class StadiumCatalog {
    public record Level(int level, String name, int capacity, long price) {
    }

    private static final List<Level> LEVELS = List.of(
            new Level(1, "Stade municipal", 1_000, 0),
            new Level(2, "Stade local", 5_000, 1_000),
            new Level(3, "Stade régional", 15_000, 5_000),
            new Level(4, "Stade professionnel", 35_000, 20_000),
            new Level(5, "Stade international", 70_000, 100_000));

    private StadiumCatalog() {
    }

    static List<Level> levels() {
        return LEVELS;
    }

    static Level at(int level) {
        return level >= 1 && level <= LEVELS.size() ? LEVELS.get(level - 1) : null;
    }
}
