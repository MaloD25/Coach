package com.malo.coach.calendar;

import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static com.malo.coach.calendar.OfficialCareerResult.Outcome.*;

class SupporterCompetitionTest {
    @ParameterizedTest
    @CsvSource({
        "PILOT_LEAGUE, 150, 3000",
        "NATIONAL_CUP, 200, 2000",
        "EUROPA_LEAGUE, 250, 5000",
        "CHAMPIONS_LEAGUE, 500, 10000"
    })
    void appliesCompetitionRates(SupporterCompetition competition, int win, int trophy) {
        assertEquals(win, competition.matchDelta(WIN, OptionalDouble.empty()));
        assertEquals(win, competition.matchDelta(WIN, OptionalDouble.of(83)));
        assertEquals(win + 300, competition.matchDelta(WIN, OptionalDouble.of(83.01)));
        assertEquals(0, competition.matchDelta(DRAW, OptionalDouble.of(90)));
        assertEquals(-50, competition.matchDelta(LOSS, OptionalDouble.of(90)));
        assertEquals(trophy, competition.trophyBonus());
    }

    @Test
    void usesShootoutForSupporterOutcome() {
        var cup = SupporterCompetition.NATIONAL_CUP;
        var opponent = OptionalDouble.of(86);
        assertEquals(500, cup.matchDelta(fromScore(1, 1, 5, 4), opponent));
        assertEquals(-50, cup.matchDelta(fromScore(1, 1, 4, 5), opponent));
    }
}
