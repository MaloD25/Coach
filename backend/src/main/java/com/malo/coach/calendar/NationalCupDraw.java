package com.malo.coach.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

final class NationalCupDraw {

    private static final int TEAM_COUNT = 8;

    List<QuarterFinal> draw(
            List<Long> teamIds,
            LocalDate firstDay,
            LocalDate lastDay,
            Set<LocalDate> occupiedDays,
            Random random) {
        if (teamIds == null || teamIds.size() != TEAM_COUNT
                || teamIds.stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(teamIds).size() != TEAM_COUNT) {
            throw new IllegalArgumentException(
                    "Le tirage exige huit identifiants d'équipes positifs et distincts.");
        }

        Objects.requireNonNull(firstDay, "La date de début est obligatoire.");
        Objects.requireNonNull(lastDay, "La date de fin est obligatoire.");
        Objects.requireNonNull(occupiedDays, "Les dates occupées sont obligatoires.");
        Objects.requireNonNull(random, "Le générateur aléatoire est obligatoire.");

        if (lastDay.isBefore(firstDay)) {
            throw new IllegalArgumentException(
                    "La date de fin ne peut pas précéder la date de début.");
        }

        LocalDate matchDay = findFreeWednesday(firstDay, lastDay, occupiedDays);

        List<Long> shuffled = new ArrayList<>(teamIds);
        Collections.shuffle(shuffled, random);

        List<QuarterFinal> fixtures = new ArrayList<>(TEAM_COUNT / 2);

        for (int index = 0; index < TEAM_COUNT; index += 2) {
            fixtures.add(new QuarterFinal(
                    index / 2 + 1,
                    matchDay,
                    shuffled.get(index),
                    shuffled.get(index + 1)));
        }

        return List.copyOf(fixtures);
    }

    private LocalDate findFreeWednesday(
            LocalDate firstDay, LocalDate lastDay, Set<LocalDate> occupiedDays) {
        LocalDate day = firstDay.with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));

        while (!day.isAfter(lastDay)) {
            if (!occupiedDays.contains(day)) {
                return day;
            }
            day = day.plusWeeks(1);
        }

        throw new IllegalArgumentException("Aucun mercredi libre pour les quarts de finale.");
    }

    record QuarterFinal(int slot, LocalDate scheduledOn, long homeTeamId, long awayTeamId) {
    }
}