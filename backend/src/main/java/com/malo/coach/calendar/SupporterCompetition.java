package com.malo.coach.calendar;

import java.util.OptionalDouble;

enum SupporterCompetition {
    PILOT_LEAGUE(150, 3_000),
    NATIONAL_CUP(200, 2_000),
    EUROPA_LEAGUE(250, 5_000),
    CHAMPIONS_LEAGUE(500, 10_000);

    private final int winBonus;
    private final int trophyBonus;

    SupporterCompetition(int winBonus, int trophyBonus) {
        this.winBonus = winBonus;
        this.trophyBonus = trophyBonus;
    }

    int matchDelta(int goals, int conceded, Integer penalties, Integer opposingPenalties,
            OptionalDouble opponentRating) {
        int outcome = Integer.compare(goals, conceded);
        if (outcome == 0 && penalties != null && opposingPenalties != null) {
            outcome = Integer.compare(penalties, opposingPenalties);
        }
        return switch (outcome) {
            case 1 -> winBonus + (opponentRating.orElse(0) > 83 ? 300 : 0);
            case -1 -> -50;
            default -> 0;
        };
    }

    int trophyBonus() {
        return trophyBonus;
    }
}
