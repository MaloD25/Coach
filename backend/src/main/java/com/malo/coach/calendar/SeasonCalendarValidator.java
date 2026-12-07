package com.malo.coach.calendar;

import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.CHAMPIONS_LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.EUROPA_LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.LEAGUE;
import static com.malo.coach.calendar.SeasonCalendarPlan.Competition.NATIONAL_CUP;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.malo.coach.calendar.SeasonCalendarPlan.Competition;
import com.malo.coach.calendar.SeasonCalendarPlan.Slot;

final class SeasonCalendarValidator {
    private static final int MIN_REST_DAYS = 3;

    void validate(SeasonCalendarPlan plan) {
        var dates = new EnumMap<Competition, List<LocalDate>>(Competition.class);
        for (var competition : Competition.values()) {
            var slots = plan.slots(competition);
            validateSlots(plan, competition, slots);
            dates.put(competition, slots.stream().map(Slot::date).toList());
        }

        var league = dates.get(LEAGUE);
        var cup = dates.get(NATIONAL_CUP);
        var champions = dates.get(CHAMPIONS_LEAGUE);
        var europa = dates.get(EUROPA_LEAGUE);
        validateFinals(league.getLast(), List.of(cup.getLast(), champions.getLast(), europa.getLast()));
        validateCompetitionWeeks(cup, champions, europa);

        // Au plus une compétition européenne par club. Exemptions, éliminations et absence
        // de qualification retirent des dates à ces parcours et ne réduisent pas le repos.
        var domestic = new ArrayList<>(league);
        domestic.addAll(cup);
        validateRest("club national en C1", domestic, champions);
        validateRest("club national en C3", domestic, europa);
        validateRest("club étranger en C1", league, champions);
        validateRest("club étranger en C3", league, europa);
    }

    private static void validateSlots(SeasonCalendarPlan plan, Competition competition, List<Slot> slots) {
        var format = plan.format();
        int first = format.firstRound(competition);
        int expected = format.lastRound(competition) - first + 1;
        if (slots.size() != expected) {
            throw new IllegalArgumentException(competition + " : " + expected + " créneaux attendus, "
                    + slots.size() + " reçus.");
        }

        LocalDate previous = null;
        for (int index = 0; index < slots.size(); index++) {
            var slot = slots.get(index);
            int round = first + index;
            if (slot.round() != round || slot.phase() != format.phase(competition, round)
                    || slot.leg() != format.leg(competition, round)) {
                throw new IllegalArgumentException(competition + " : identité, phase ou manche invalide pour le tour " + round + ".");
            }
            if (slot.date().isBefore(plan.startsOn()) || slot.date().isAfter(plan.endsOn())) {
                throw new IllegalArgumentException(competition + " : date hors saison pour le tour " + round + " (" + slot.date() + ").");
            }
            if (previous != null && !slot.date().isAfter(previous)) {
                throw new IllegalArgumentException(competition + " : ordre des dates invalide au tour " + round + " (" + slot.date() + ").");
            }
            previous = slot.date();
        }
    }

    private static void validateFinals(LocalDate lastLeagueDate, List<LocalDate> finals) {
        if (Set.copyOf(finals).size() != finals.size()) {
            throw new IllegalArgumentException("Les trois finales doivent se jouer à des dates distinctes.");
        }
        for (var date : finals) {
            if (date.getMonth() != Month.MAY || !date.isAfter(lastLeagueDate)) {
                throw new IllegalArgumentException("La finale du " + date + " doit se jouer en mai après le championnat.");
            }
        }
    }

    private static void validateCompetitionWeeks(List<LocalDate> cup, List<LocalDate> champions, List<LocalDate> europa) {
        var cupWeeks = cup.stream().map(SeasonCalendarValidator::monday).collect(Collectors.toSet());
        Stream.concat(champions.stream(), europa.stream()).forEach(date -> {
            if (cupWeeks.contains(monday(date))) {
                throw new IllegalArgumentException("La semaine du " + monday(date) + " contient une rencontre de coupe nationale et d'Europe.");
            }
        });
    }

    private static LocalDate monday(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private static void validateRest(String path, List<LocalDate> domesticDates, List<LocalDate> europeanDates) {
        var dates = Stream.concat(domesticDates.stream(), europeanDates.stream()).sorted().toList();
        for (int index = 1; index < dates.size(); index++) {
            var previous = dates.get(index - 1);
            var next = dates.get(index);
            long days = ChronoUnit.DAYS.between(previous, next);
            if (days < MIN_REST_DAYS) {
                throw new IllegalArgumentException(path + " : repos insuffisant entre " + previous + " et " + next
                        + " (" + days + " jours).");
            }
        }
    }
}
