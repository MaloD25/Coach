package com.malo.coach.calendar;

import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.CHAMPIONS_LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.EUROPA_LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.NATIONAL_CUP;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.malo.coach.calendar.SeasonCalendarPlan.Competition;
import com.malo.coach.calendar.SeasonCalendarPlan.Slot;

class SeasonCalendarValidatorTest {
    private final SeasonCalendarPlan plan = new SeasonCalendarPlanner().plan(2026, 20);
    private final SeasonCalendarValidator validator = new SeasonCalendarValidator();

    @Test
    void rejectsMissingLeagueDayAndMissingFinal() {
        rejects(slots -> slots.remove(slot(slots, LEAGUE, 2)), "38 créneaux attendus");
        rejects(slots -> slots.remove(slot(slots, EUROPA_LEAGUE, 13)), "7 créneaux attendus");
    }

    @Test
    void rejectsDuplicateSlotIdentityEvenWithTheRightCount() {
        rejects(slots -> slots.set(slots.indexOf(slot(slots, LEAGUE, 2)), slot(slots, LEAGUE, 1)),
                "identité, phase ou manche invalide");
    }

    @Test
    void rejectsDatesOutsideTheSeason() {
        rejects(slots -> move(slots, CHAMPIONS_LEAGUE, 13, plan.endsOn().plusDays(1)), "date hors saison");
        rejects(slots -> move(slots, LEAGUE, 1, plan.startsOn().minusDays(1)), "date hors saison");
    }

    @Test
    void rejectsTwoMatchesOnTheSameDayOrTooClose() {
        rejects(slots -> move(slots, NATIONAL_CUP, 1, LocalDate.of(2026, 9, 12)), "0 jours");
        rejects(slots -> move(slots, LEAGUE, 2, plan.startsOn().plusDays(2)), "2 jours");
    }

    @Test
    void rejectsANationalCupWeekThatAlreadyContainsEurope() {
        rejects(slots -> move(slots, NATIONAL_CUP, 1, LocalDate.of(2026, 9, 15)),
                "contient une rencontre de coupe nationale et d'Europe");
    }

    @Test
    void rejectsOutOfOrderRoundsAndReturnBeforeFirstLeg() {
        rejects(slots -> move(slots, NATIONAL_CUP, 2, LocalDate.of(2026, 9, 8)), "ordre des dates invalide");
        rejects(slots -> move(slots, EUROPA_LEAGUE, 8, LocalDate.of(2027, 1, 13)), "ordre des dates invalide");
    }

    @Test
    void rejectsWrongPhaseOrLegEvenWhenDatesAreValid() {
        rejects(slots -> {
            var firstLeg = slot(slots, CHAMPIONS_LEAGUE, 7);
            slots.set(slots.indexOf(firstLeg), new Slot(firstLeg.competition(), firstLeg.phase(), 7, 2, firstLeg.date()));
        }, "identité, phase ou manche invalide");
    }

    @Test
    void rejectsFinalBeforeLastLeagueDayOrDuplicateFinalDate() {
        rejects(slots -> move(slots, NATIONAL_CUP, 5, LocalDate.of(2027, 4, 28)), "en mai après le championnat");
        rejects(slots -> move(slots, LEAGUE, 38, LocalDate.of(2027, 5, 15)), "en mai après le championnat");
        rejects(slots -> move(slots, EUROPA_LEAGUE, 13, LocalDate.of(2027, 5, 26)), "dates distinctes");
    }

    @Test
    void acceptsValidDatesThatDifferFromThePlannerGrid() {
        var slots = new ArrayList<>(plan.slots());
        move(slots, LEAGUE, 2, LocalDate.of(2026, 8, 23));
        assertDoesNotThrow(() -> validator.validate(new SeasonCalendarPlan(plan.startYear(), plan.format(), slots)));
    }

    private void rejects(Consumer<ArrayList<Slot>> corruption, String diagnostic) {
        var slots = new ArrayList<>(plan.slots());
        corruption.accept(slots);
        var invalid = new SeasonCalendarPlan(plan.startYear(), plan.format(), slots);
        var error = assertThrows(IllegalArgumentException.class, () -> validator.validate(invalid));
        assertTrue(error.getMessage().contains(diagnostic), error::getMessage);
    }

    private static Slot slot(ArrayList<Slot> slots, Competition competition, int round) {
        return slots.stream().filter(slot -> slot.competition() == competition && slot.round() == round)
                .findFirst().orElseThrow();
    }

    private static void move(ArrayList<Slot> slots, Competition competition, int round, LocalDate date) {
        var original = slot(slots, competition, round);
        slots.set(slots.indexOf(original), new Slot(competition, original.phase(), round, original.leg(), date));
    }
}
