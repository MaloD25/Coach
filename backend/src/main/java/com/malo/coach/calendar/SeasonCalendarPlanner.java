package com.malo.coach.calendar;

import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.CHAMPIONS_LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.EUROPA_LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.NATIONAL_CUP;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.WEDNESDAY;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.malo.coach.calendar.SeasonCalendarPlan.Competition;
import com.malo.coach.calendar.SeasonCalendarPlan.Slot;

final class SeasonCalendarPlanner {
    // Semaines relatives à celle du premier samedi à partir du 15 août.
    private static final int LAST_LEAGUE_WEEK = 38;
    private static final Set<Integer> REST_WEEKS = Set.of(20, 21);
    private static final Set<Integer> LEAGUE_BREAKS_AT_18 = Set.of(12, 17);
    private static final List<Integer> MIDWEEK_LEAGUE_AT_20 = List.of(4, 26);
    private static final List<Integer> CUP_WEEKS = List.of(5, 11, 22, 32);
    private static final List<Integer> CHAMPIONS_LEAGUE_WEEKS = List.of(6, 8, 10, 13, 16, 19);
    private static final List<Integer> EUROPEAN_KNOCKOUT_WEEKS = List.of(23, 25, 28, 30, 34, 36);

    SeasonCalendarPlan plan(int startYear, int leagueTeams) {
        SeasonCalendarPlan.requireSupportedYear(startYear);
        var format = SeasonCalendarFormat.forTeams(leagueTeams);
        var weekOne = LocalDate.of(startYear, 8, 15).with(TemporalAdjusters.nextOrSame(SATURDAY))
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var championsFinal = LocalDate.of(startYear + 1, 5, 31).with(TemporalAdjusters.previousOrSame(WEDNESDAY));

        var slots = new ArrayList<Slot>();
        addSlots(slots, format, LEAGUE, leagueDates(weekOne, format));
        addSlots(slots, format, NATIONAL_CUP, withFinal(dates(weekOne, CUP_WEEKS, WEDNESDAY),
                championsFinal.minusWeeks(2)));
        var championsDates = new ArrayList<>(dates(weekOne, CHAMPIONS_LEAGUE_WEEKS, WEDNESDAY));
        championsDates.addAll(dates(weekOne, EUROPEAN_KNOCKOUT_WEEKS, WEDNESDAY));
        addSlots(slots, format, CHAMPIONS_LEAGUE, withFinal(championsDates, championsFinal));
        addSlots(slots, format, EUROPA_LEAGUE, withFinal(dates(weekOne, EUROPEAN_KNOCKOUT_WEEKS, THURSDAY),
                championsFinal.with(TemporalAdjusters.previous(THURSDAY))));

        var plan = new SeasonCalendarPlan(startYear, format, slots);
        new SeasonCalendarValidator().validate(plan);
        return plan;
    }

    private static List<LocalDate> leagueDates(LocalDate weekOne, SeasonCalendarFormat format) {
        var dates = new ArrayList<LocalDate>();
        for (int week = 1; week <= LAST_LEAGUE_WEEK; week++) {
            if (REST_WEEKS.contains(week) || (format == SeasonCalendarFormat.TEAMS_18 && LEAGUE_BREAKS_AT_18.contains(week))) {
                continue;
            }
            var weekendDay = EUROPEAN_KNOCKOUT_WEEKS.contains(week) ? SUNDAY : SATURDAY;
            dates.add(date(weekOne, week, weekendDay));
        }
        if (format == SeasonCalendarFormat.TEAMS_20) {
            dates.addAll(dates(weekOne, MIDWEEK_LEAGUE_AT_20, WEDNESDAY));
        }
        return dates.stream().sorted().toList();
    }

    private static List<LocalDate> dates(LocalDate weekOne, List<Integer> weeks, DayOfWeek day) {
        return weeks.stream().map(week -> date(weekOne, week, day)).toList();
    }

    private static LocalDate date(LocalDate weekOne, int week, DayOfWeek day) {
        return weekOne.plusWeeks(week - 1L).plusDays(day.getValue() - 1L);
    }

    private static List<LocalDate> withFinal(List<LocalDate> rounds, LocalDate finalDate) {
        var dates = new ArrayList<>(rounds);
        dates.add(finalDate);
        return dates;
    }

    private static void addSlots(List<Slot> slots, SeasonCalendarFormat format, Competition competition,
            List<LocalDate> dates) {
        for (int index = 0; index < dates.size(); index++) {
            int round = format.firstRound(competition) + index;
            slots.add(new Slot(competition, format.phase(competition, round), round, format.leg(competition, round),
                    dates.get(index)));
        }
    }
}
