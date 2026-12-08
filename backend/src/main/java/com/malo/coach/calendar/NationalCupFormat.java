package com.malo.coach.calendar;

import java.util.List;

enum NationalCupFormat {
    HISTORICAL(8, List.of(Phase.QUARTER_FINAL, Phase.SEMI_FINAL, Phase.FINAL)),
    FULL_18(18, List.of(Phase.PRELIMINARY, Phase.ROUND_OF_16, Phase.QUARTER_FINAL, Phase.SEMI_FINAL, Phase.FINAL)),
    FULL_20(20, FULL_18.phases);

    enum Phase { PRELIMINARY, ROUND_OF_16, QUARTER_FINAL, SEMI_FINAL, FINAL }

    // Alias c = compétition nationale. Les éditions historiques n'ont pas de marqueur.
    static final String FINAL_ROUND_SQL = "CASE WHEN c.national_cup_team_count IS NULL THEN 3 ELSE 5 END";
    private static final EuropeanMatchRules SINGLE_MATCH = new EuropeanMatchRules(false, true, 0, 0);

    private static final EuropeanMatchRules NEUTRAL_FINAL = new EuropeanMatchRules(true, true, 0, 0);

    static EuropeanMatchRules fullMatchRules(int round) {
        return round == finalRound(true) ? NEUTRAL_FINAL : SINGLE_MATCH;
    }

    private final int teams;
    private final List<Phase> phases;

    NationalCupFormat(int teams, List<Phase> phases) {
        this.teams = teams;
        this.phases = phases;
    }

    static NationalCupFormat forTeams(int teams) {
        return switch (teams) {
            case 8 -> HISTORICAL;
            case 18 -> FULL_18;
            case 20 -> FULL_20;
            default -> throw new IllegalArgumentException("Nombre de participants à la coupe non pris en charge.");
        };
    }

    static int finalRound(boolean full) {
        return (full ? FULL_18 : HISTORICAL).rounds();
    }

    boolean full() {
        return this != HISTORICAL;
    }

    int teams() {
        return teams;
    }

    int rounds() {
        return phases.size();
    }

    Phase phase(int round) {
        if (round < 1 || round > rounds()) {
            throw new IllegalArgumentException("Tour de coupe inconnu.");
        }
        return phases.get(round - 1);
    }

    int matches(int round) {
        return switch (phase(round)) {
            case PRELIMINARY -> teams - 16;
            case ROUND_OF_16 -> 8;
            case QUARTER_FINAL -> 4;
            case SEMI_FINAL -> 2;
            case FINAL -> 1;
        };
    }

    int exemptions() {
        return full() ? teams - 2 * matches(1) : 0;
    }
}
