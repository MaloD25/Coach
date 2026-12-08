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

    FullDraw drawFull(List<Long> participants, List<Long> ranking, Random random) {
        if (participants == null || ranking == null) {
            throw new IllegalArgumentException("Les inscrits et le classement de référence sont obligatoires.");
        }
        var format = NationalCupFormat.forTeams(participants.size());
        var eligible = new HashSet<>(participants);
        if (!format.full() || eligible.size() != format.teams()
                || participants.stream().anyMatch(id -> id == null || id <= 0)
                || ranking.size() != format.teams() || !eligible.equals(new HashSet<>(ranking))) {
            throw new IllegalArgumentException("Le classement de référence doit contenir exactement les inscrits de la coupe.");
        }
        Objects.requireNonNull(random, "Le générateur aléatoire est obligatoire.");

        var prelim = new ArrayList<>(ranking.subList(format.exemptions(), ranking.size()));
        Collections.shuffle(prelim, random);
        List<Pair> pairs = new ArrayList<>();
        List<Seed> seeds = new ArrayList<>();
        ranking.subList(0, format.exemptions()).forEach(id -> seeds.add(new Seed(id, null)));
        for (int i = 0; i < prelim.size(); i += 2) {
            pairs.add(new Pair(prelim.get(i), prelim.get(i + 1)));
            seeds.add(new Seed(null, pairs.size()));
        }
        Collections.shuffle(seeds, random);
        return new FullDraw(format, List.copyOf(pairs), List.copyOf(seeds));
    }

    record Pair(long home, long away) {
    }

    record Seed(Long teamId, Integer preliminarySlot) {
        long resolve(List<Long> winners) {
            return teamId != null ? teamId : winners.get(preliminarySlot - 1);
        }
    }

    record FullDraw(NationalCupFormat format, List<Pair> preliminaries, List<Seed> seeds) {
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