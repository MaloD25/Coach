package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

record SeasonCalendarPlan(int startYear, SeasonCalendarFormat format, List<Slot> slots) {
    private static final int LAST_START_YEAR = 9998;

    SeasonCalendarPlan {
        requireSupportedYear(startYear);
        Objects.requireNonNull(format, "Le format du calendrier est obligatoire.");
        slots = List.copyOf(slots);
    }

    static void requireSupportedYear(int startYear) {
        if (startYear < 1 || startYear > LAST_START_YEAR) {
            throw new IllegalArgumentException("L'année de départ doit être comprise entre 1 et 9998.");
        }
    }

    LocalDate startsOn() {
        return LocalDate.of(startYear, 8, 15);
    }

    LocalDate endsOn() {
        return LocalDate.of(startYear + 1, 5, 31);
    }

    List<Slot> slots(Competition competition) {
        return slots.stream().filter(slot -> slot.competition() == competition)
                .sorted(Comparator.comparingInt(Slot::round)).toList();
    }

    List<LocalDate> dates(Competition competition) {
        return slots(competition).stream().map(Slot::date).toList();
    }

    enum Competition { LEAGUE, NATIONAL_CUP, CHAMPIONS_LEAGUE, EUROPA_LEAGUE }

    enum Phase { LEAGUE, PRELIMINARY, ROUND_OF_16, QUARTER_FINAL, SEMI_FINAL, FINAL }

    // round et leg reprennent les conventions des repositories existants.
    record Slot(Competition competition, Phase phase, int round, int leg, LocalDate date) {
        Slot {
            Objects.requireNonNull(competition, "La compétition est obligatoire.");
            Objects.requireNonNull(phase, "La phase est obligatoire.");
            Objects.requireNonNull(date, "La date du créneau est obligatoire.");
        }
    }
}
