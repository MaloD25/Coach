package com.malo.coach.calendar;

import com.malo.coach.club.EuropeanChoice;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
            requireExclusive(championsLeague, europaLeague);
        }
    }

    /** Les classements doivent déjà être filtrés par ChampionsLeagueRankings. */
    static Allocation firstSeason(long domestic, Map<Long, List<Long>> rankings, EuropeanChoice choice,
                                  RandomGenerator random) {
        return allocate(domestic, rankings, Objects.requireNonNull(choice), random);
    }

    static Allocation laterSeason(long domestic, Map<Long, List<Long>> rankings, int officialPlayerPosition,
                                  RandomGenerator random) {
        return allocate(domestic, rankings, choiceForPosition(officialPlayerPosition), random);
    }

    static EuropeanChoice choiceForPosition(int officialPlayerPosition) {
        if (officialPlayerPosition < 1) {
            throw new IllegalArgumentException("La position officielle du club utilisateur est obligatoire.");
        }
        return officialPlayerPosition <= 4 ? EuropeanChoice.CHAMPIONS_LEAGUE
                : officialPlayerPosition <= 7 ? EuropeanChoice.EUROPA_LEAGUE : EuropeanChoice.NONE;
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

    static void requireExclusive(List<Participant> champions, List<Participant> europa) {
        var identities = new HashSet<Long>();
        // Un seul identifiant réel nul représente le club utilisateur.
        if (java.util.stream.Stream.concat(champions.stream(), europa.stream())
                .anyMatch(participant -> !identities.add(participant.realClubId()))) {
            throw new IllegalStateException("Les inscriptions européennes se chevauchent ou contiennent des doublons.");
        }
    }

    static Map<Long, List<Long>> eligibleRankings(FullSeasonParticipants.Selection selection,
            Map<Long, List<Long>> reference) {
        var eligible = selection.eligibleRealClubIdsByLeague();
        if (!eligible.keySet().equals(reference.keySet())) {
            throw new IllegalArgumentException("La référence européenne doit couvrir les cinq divisions inscrites.");
        }
        validate(selection.domesticLeagueId(), reference);

        var divisionsByClub = new LinkedHashMap<Long, Long>();
        eligible.forEach((division, ids) -> ids.forEach(id -> divisionsByClub.put(id, division)));
        divisionsByClub.put(selection.replacedRealClubId(), selection.domesticLeagueId());
        var result = new LinkedHashMap<Long, List<Long>>();
        reference.forEach((division, ids) -> {
            if (ids.stream().anyMatch(id -> divisionsByClub.containsKey(id)
                    && !division.equals(divisionsByClub.get(id)))) {
                throw new IllegalArgumentException("Un club classé appartient à une autre division.");
            }
            var allowed = new HashSet<>(eligible.get(division));
            result.put(division, ids.stream().filter(allowed::contains).toList());
        });
        return Map.copyOf(result);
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

    static void validateHistoricalCapacity(long domestic, Map<Long, List<Long>> rankings, EuropeanChoice choice) {
        validate(domestic, rankings);
        int domesticRealClubs = choice == EuropeanChoice.NONE ? 7 : 6;
        if (rankings.entrySet().stream().anyMatch(entry ->
                entry.getValue().size() < (entry.getKey() == domestic ? domesticRealClubs : 9))) {
            throw new IllegalArgumentException("La référence historique ne permet pas de respecter les quotas européens.");
        }
    }
}
