package com.malo.coach.calendar;

import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.CHAMPIONS_LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.EUROPA_LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.NATIONAL_CUP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SeasonCalendarPlannerTest {
    private final SeasonCalendarPlanner planner = new SeasonCalendarPlanner();

    @ParameterizedTest
    @CsvSource({"18,34,0", "20,38,2"})
    void producesThe2026Calendar(int teams, int leagueRounds, int midweekRounds) {
        var plan = planner.plan(2026, teams);
        assertEquals(plan, planner.plan(2026, teams));
        assertEquals(LocalDate.of(2026, 8, 15), plan.startsOn());
        assertEquals(LocalDate.of(2027, 5, 31), plan.endsOn());
        assertEquals(leagueRounds, plan.slots(LEAGUE).size());
        assertEquals(midweekRounds, plan.dates(LEAGUE).stream()
                .filter(date -> date.getDayOfWeek().getValue() < DayOfWeek.SATURDAY.getValue()).count());
        assertEquals(LocalDate.of(2027, 5, 1), plan.dates(LEAGUE).getLast());
        assertEquals(LocalDate.of(2027, 5, 12), plan.dates(NATIONAL_CUP).getLast());
        assertEquals(LocalDate.of(2027, 5, 20), plan.dates(EUROPA_LEAGUE).getLast());
        assertEquals(LocalDate.of(2027, 5, 26), plan.dates(CHAMPIONS_LEAGUE).getLast());
        assertThrows(UnsupportedOperationException.class, () -> plan.slots().clear());
        assertThrows(UnsupportedOperationException.class, () -> plan.dates(NATIONAL_CUP).clear());
        assertThrows(UnsupportedOperationException.class, () -> plan.slots(CHAMPIONS_LEAGUE).clear());
        var source = new ArrayList<>(plan.slots());
        var copy = new SeasonCalendarPlan(2026, plan.format(), source);
        source.clear();
        assertEquals(plan, copy);
        System.out.printf("SEASON-05 2026–2027, %d équipes : %s%n", teams, plan.dates(LEAGUE));
        System.out.printf("SEASON-05 Coupe : %s | C1 : %s | C3 : %s%n",
                plan.dates(NATIONAL_CUP), plan.dates(CHAMPIONS_LEAGUE), plan.dates(EUROPA_LEAGUE));
    }

    @Test
    void coversAGregorianCycleAnd3200MaximumPaths() {
        var startWeekdays = EnumSet.noneOf(DayOfWeek.class);
        int leapYears = 0;
        int plans = 0;
        int paths = 0;
        long started = System.nanoTime();
        for (int year = 2026; year < 2426; year++) {
            for (int teams : List.of(18, 20)) {
                var plan = planner.plan(year, teams);
                startWeekdays.add(plan.startsOn().getDayOfWeek());
                if (plan.endsOn().isLeapYear()) leapYears++;
                assertEquals(2 * (teams - 1), plan.dates(LEAGUE).size());
                assertEquals(5, plan.dates(NATIONAL_CUP).size());
                assertEquals(13, plan.dates(CHAMPIONS_LEAGUE).size());
                assertEquals(7, plan.dates(EUROPA_LEAGUE).size());
                var cupWeeks = plan.dates(NATIONAL_CUP).stream().map(SeasonCalendarPlannerTest::week)
                        .collect(Collectors.toSet());
                for (var europe : List.of(CHAMPIONS_LEAGUE, EUROPA_LEAGUE)) {
                    assertTrue(plan.dates(europe).stream().map(SeasonCalendarPlannerTest::week)
                            .noneMatch(cupWeeks::contains));
                    assertRestAndBounds(plan, Stream.of(plan.dates(LEAGUE), plan.dates(NATIONAL_CUP), plan.dates(europe)));
                    assertRestAndBounds(plan, Stream.of(plan.dates(LEAGUE), plan.dates(europe)));
                    paths += 2;
                }
                // Sans Europe et avec exemption, on utilise des sous-ensembles des mêmes dates.
                assertRestAndBounds(plan, Stream.of(plan.dates(LEAGUE), plan.dates(NATIONAL_CUP)));
                assertRestAndBounds(plan, Stream.of(plan.dates(LEAGUE), plan.dates(NATIONAL_CUP).subList(1, 5),
                        plan.dates(CHAMPIONS_LEAGUE)));
                plans++;
            }
        }
        assertEquals(7, startWeekdays.size());
        assertEquals(194, leapYears);
        assertEquals(800, plans);
        assertEquals(3200, paths);
        System.out.printf("SEASON-05 : %d plans, %d parcours majorants et contrôles de sous-parcours en %.1f ms%n",
                plans, paths, (System.nanoTime() - started) / 1_000_000.0);
    }

    @Test
    void rejectsUnsupportedSizesAndYearsAndAcceptsBoundaryYears() {
        assertThrows(IllegalArgumentException.class, () -> planner.plan(2026, 8));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(2026, 19));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(0, 18));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(9999, 20));
        assertThrows(IllegalArgumentException.class, () -> planner.plan(Integer.MAX_VALUE, 20));
        assertEquals(1, planner.plan(1, 18).startsOn().getYear());
        assertEquals(9999, planner.plan(9998, 20).endsOn().getYear());
        assertEquals(Set.of(2026, 2027), planner.plan(2026, 18).slots().stream()
                .map(slot -> slot.date().getYear()).collect(Collectors.toSet()));
    }

    private static void assertRestAndBounds(SeasonCalendarPlan plan, Stream<List<LocalDate>> parts) {
        var dates = parts.flatMap(List::stream).sorted().toList();
        assertTrue(!dates.getFirst().isBefore(plan.startsOn()) && !dates.getLast().isAfter(plan.endsOn()));
        for (int index = 1; index < dates.size(); index++) {
            assertTrue(ChronoUnit.DAYS.between(dates.get(index - 1), dates.get(index)) >= 3);
        }
    }

    private static LocalDate week(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
