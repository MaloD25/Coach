package com.malo.coach.calendar;

import com.malo.coach.calendar.SeasonCalendarPlan.Competition;
import com.malo.coach.calendar.SeasonCalendarPlan.Phase;

enum SeasonCalendarFormat {
    TEAMS_18(NationalCupFormat.FULL_18),
    TEAMS_20(NationalCupFormat.FULL_20);

    private static final int EUROPEAN_LEAGUE_ROUNDS = 6;
    private static final int EUROPEAN_FINAL_ROUND = 13;
    private final NationalCupFormat cup;

    SeasonCalendarFormat(NationalCupFormat cup) {
        this.cup = cup;
    }

    static SeasonCalendarFormat forTeams(int teams) {
        return switch (teams) {
            case 18 -> TEAMS_18;
            case 20 -> TEAMS_20;
            default -> throw new IllegalArgumentException("Un calendrier complet exige 18 ou 20 équipes.");
        };
    }

    int teams() {
        return cup.teams();
    }

    int firstRound(Competition competition) {
        // La C3 partage la numérotation des tours éliminatoires de la C1 en base.
        return competition == Competition.EUROPA_LEAGUE ? EUROPEAN_LEAGUE_ROUNDS + 1 : 1;
    }

    int lastRound(Competition competition) {
        return switch (competition) {
            case LEAGUE -> 2 * (teams() - 1);
            case NATIONAL_CUP -> cup.rounds();
            case CHAMPIONS_LEAGUE, EUROPA_LEAGUE -> EUROPEAN_FINAL_ROUND;
        };
    }

    Phase phase(Competition competition, int round) {
        return switch (competition) {
            case LEAGUE -> Phase.LEAGUE;
            case NATIONAL_CUP -> Phase.valueOf(cup.phase(round).name());
            case CHAMPIONS_LEAGUE, EUROPA_LEAGUE -> switch (round) {
                case 7, 8 -> Phase.ROUND_OF_16;
                case 9, 10 -> Phase.QUARTER_FINAL;
                case 11, 12 -> Phase.SEMI_FINAL;
                case EUROPEAN_FINAL_ROUND -> Phase.FINAL;
                default -> Phase.LEAGUE;
            };
        };
    }

    int leg(Competition competition, int round) {
        boolean european = competition == Competition.CHAMPIONS_LEAGUE || competition == Competition.EUROPA_LEAGUE;
        return european && round > EUROPEAN_LEAGUE_ROUNDS && round % 2 == 0 ? 2 : 1;
    }
}
