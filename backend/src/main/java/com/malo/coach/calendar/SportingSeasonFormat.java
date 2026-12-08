package com.malo.coach.calendar;

enum SportingSeasonFormat {
    LEGACY, FULL_18, FULL_20;

    boolean full() {
        return this != LEGACY;
    }

    int teams() {
        return switch (this) {
            case LEGACY -> 8;
            case FULL_18 -> 18;
            case FULL_20 -> 20;
        };
    }

    static SportingSeasonFormat forPlan(SeasonCalendarPlan plan) {
        return switch (plan.format()) {
            case TEAMS_18 -> FULL_18;
            case TEAMS_20 -> FULL_20;
        };
    }
}
