package com.malo.coach.calendar;

import com.malo.coach.club.EuropeanChoice;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.random.RandomGenerator;

final class EuropeanQualification {
    private EuropeanQualification() {
    }

    record Participant(long leagueId, Long realClubId) {
    }

    record Allocation(List<Participant> championsLeague, List<Participant> europaLeague, long extraLeagueId) {
        Allocation {
            championsLeague = List.copyOf(championsLeague);
            europaLeague = List.copyOf(europaLeague);
        }
    }

    /** Les classements doivent déjà être filtrés par ChampionsLeagueRankings. */
    static Allocation firstSeason(long domestic, Map<Long, List<Long>> rankings, EuropeanChoice choice,
                                  RandomGenerator random) {
        return allocate(domestic, rankings, Objects.requireNonNull(choice), random);
    }

    static Allocation laterSeason(long domestic, Map<Long, List<Long>> rankings, int officialPlayerPosition,
                                  RandomGenerator random) {
        if (officialPlayerPosition < 1) {
            throw new IllegalArgumentException("La position officielle du club utilisateur est obligatoire.");
        }
        var choice = officialPlayerPosition <= 4 ? EuropeanChoice.CHAMPIONS_LEAGUE
                : officialPlayerPosition <= 7 ? EuropeanChoice.EUROPA_LEAGUE : EuropeanChoice.NONE;
        return allocate(domestic, rankings, choice, random);
    }

    private static Allocation allocate(long domestic, Map<Long, List<Long>> rankings, EuropeanChoice choice,
                                       RandomGenerator random) {
        validate(domestic, rankings);
        var foreign = rankings.keySet().stream().filter(league -> league != domestic).sorted().toList();
        long extra = foreign.get(random.nextInt(foreign.size()));
        var champions = championsLeague(domestic, rankings, choice == EuropeanChoice.CHAMPIONS_LEAGUE);
        List<Participant> europa = new ArrayList<>();
        for (long league : rankings.keySet().stream().sorted().toList()) {
            int offset = championsClubQuota(league, domestic, choice == EuropeanChoice.CHAMPIONS_LEAGUE);
            boolean includePlayer = league == domestic && choice == EuropeanChoice.EUROPA_LEAGUE;
            int quota = (league == extra ? 4 : 3) - (includePlayer ? 1 : 0);
            if (includePlayer) europa.add(new Participant(league, null));
            select(europa, league, rankings.get(league), offset, quota);
        }
        return new Allocation(champions, europa, extra);
    }

    static List<Participant> championsLeague(long domestic, Map<Long, List<Long>> rankings, boolean includePlayer) {
        List<Participant> participants = new ArrayList<>();
        for (long league : rankings.keySet().stream().sorted().toList()) {
            if (league == domestic && includePlayer) participants.add(new Participant(league, null));
            select(participants, league, rankings.get(league), 0, championsClubQuota(league, domestic, includePlayer));
        }
        return participants;
    }

    private static int championsClubQuota(long league, long domestic, boolean includePlayer) {
        return league != domestic ? 5 : includePlayer ? 3 : 4;
    }

    private static void select(List<Participant> participants, long league, List<Long> ranking, int offset, int quota) {
        if (ranking.size() < offset + quota) {
            throw new IllegalArgumentException("Classement incomplet pour le championnat " + league + ".");
        }
        ranking.subList(offset, offset + quota).forEach(id -> participants.add(new Participant(league, id)));
    }

    static void validate(long domestic, Map<Long, List<Long>> rankings) {
        if (rankings == null || rankings.size() != 5 || !rankings.containsKey(domestic)
                || rankings.keySet().stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Le tirage exige cinq championnats distincts, dont celui du club.");
        }
        var seen = new HashSet<Long>();
        for (var ranking : rankings.values()) {
            if (ranking == null || ranking.stream().anyMatch(id -> id == null || id <= 0 || !seen.add(id))) {
                throw new IllegalArgumentException("Les classements sont requis et leurs clubs doivent être valides et distincts.");
            }
        }
    }
}
