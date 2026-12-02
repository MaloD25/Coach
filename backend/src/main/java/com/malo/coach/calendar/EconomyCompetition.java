package com.malo.coach.calendar;

enum EconomyCompetition {
    PILOT_LEAGUE(25, 1_000),
    NATIONAL_CUP(15, 500),
    EUROPA_LEAGUE(50, 2_500),
    CHAMPIONS_LEAGUE(100, 10_000);

    private final long winPrize;
    private final long titlePrize;

    EconomyCompetition(long winPrize, long titlePrize) {
        this.winPrize = winPrize;
        this.titlePrize = titlePrize;
    }

    long matchIncome(OfficialCareerResult.Outcome outcome) {
        return outcome == OfficialCareerResult.Outcome.WIN ? winPrize : 0;
    }

    long titlePrize() {
        return titlePrize;
    }
}
