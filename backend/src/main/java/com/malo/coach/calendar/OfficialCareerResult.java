package com.malo.coach.calendar;

import java.util.OptionalDouble;

record OfficialCareerResult(long fixtureId, long competitionId, String competitionCode,
        OptionalDouble opponentRating, Outcome outcome, boolean wonTitle) {

    enum Outcome {
        WIN, DRAW, LOSS;

        static Outcome fromScore(int goals, int conceded, Integer penalties, Integer opposingPenalties) {
            int comparison = Integer.compare(goals, conceded);
            if (comparison == 0 && penalties != null && opposingPenalties != null) {
                comparison = Integer.compare(penalties, opposingPenalties);
            }
            return switch (comparison) {
                case 1 -> WIN;
                case -1 -> LOSS;
                default -> DRAW;
            };
        }
    }
}
