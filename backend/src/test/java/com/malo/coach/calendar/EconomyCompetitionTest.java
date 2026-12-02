package com.malo.coach.calendar;

import com.malo.coach.club.Club;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.malo.coach.calendar.OfficialCareerResult.Outcome.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EconomyCompetitionTest {
    @ParameterizedTest
    @CsvSource({
        "PILOT_LEAGUE, 25, 1000",
        "NATIONAL_CUP, 15, 500",
        "EUROPA_LEAGUE, 50, 2500",
        "CHAMPIONS_LEAGUE, 100, 10000"
    })
    void appliesWinAndTitleRates(EconomyCompetition competition, long win, long title) {
        assertEquals(win, competition.matchIncome(fromScore(2, 1, null, null)));
        assertEquals(0, competition.matchIncome(fromScore(1, 1, null, null)));
        assertEquals(0, competition.matchIncome(fromScore(1, 2, null, null)));
        assertEquals(win, competition.matchIncome(fromScore(1, 1, 5, 4)));
        assertEquals(0, competition.matchIncome(fromScore(1, 1, 4, 5)));
        assertEquals(title, competition.titlePrize());
    }

    @Test
    void rejectsNegativeBalanceAndOverflowWithoutChangingBalance() {
        var club = new Club(null, "Coach FC", "Coach Arena", "Montpellier", "France");
        assertEquals(0, club.getBalance());
        assertThrows(IllegalArgumentException.class, () -> club.applyBalanceChange(-1));
        assertEquals(0, club.getBalance());
        club.applyBalanceChange(Long.MAX_VALUE);
        assertThrows(ArithmeticException.class, () -> club.applyBalanceChange(1));
        assertEquals(Long.MAX_VALUE, club.getBalance());
    }
}
