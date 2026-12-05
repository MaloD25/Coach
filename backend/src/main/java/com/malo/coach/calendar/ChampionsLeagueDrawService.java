package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

@Service
public class ChampionsLeagueDrawService {
    private static final int LEAGUE_COUNT = 5;
    private static final int TEAM_COUNT = 24;
    // Le groupe 0 est celui de quatre clubs. Les quatre autres groupes ont chacun cinq clubs.
    private static final int[] LEFT_GROUPS = {0, 0, 1, 1, 2, 2, 3, 3, 3, 4, 4, 4};
    private static final int[] RIGHT_GROUPS = {0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 4, 4};

    // À chaque journée, la colonne indique le créneau de gauche et la valeur celui de droite.
    // Les six appariements évitent le même groupe, avec au plus deux adversaires de chaque autre groupe.
    private static final List<List<Integer>> PAIRINGS = List.of(
            List.of(7, 10, 6, 11, 4, 2, 0, 3, 1, 8, 9, 5),
            List.of(3, 8, 10, 5, 0, 1, 11, 6, 7, 2, 4, 9),
            List.of(6, 11, 0, 1, 10, 9, 3, 2, 5, 7, 8, 4),
            List.of(11, 4, 8, 7, 9, 0, 2, 5, 10, 1, 3, 6),
            List.of(2, 7, 5, 9, 11, 8, 10, 1, 4, 3, 6, 0),
            List.of(8, 6, 9, 10, 3, 4, 7, 11, 0, 5, 1, 2));

    private final RealClubRepository realClubs;

    public ChampionsLeagueDrawService(RealClubRepository realClubs) {
        this.realClubs = realClubs;
    }

    /**
     * Les classements fournis contiennent les identifiants du catalogue dans l'ordre sportif.
     * Le club utilisateur, lorsqu'il participe, occupe une des quatre places nationales.
     */
    @Transactional(readOnly = true)
    public Draw prepare(long domesticLeagueId, boolean includePlayerClub,
                        Map<Long, List<Long>> rankedRealClubIds, RandomGenerator random) {
        Objects.requireNonNull(random, "Le générateur aléatoire est obligatoire.");
        if (rankedRealClubIds == null || rankedRealClubIds.size() != LEAGUE_COUNT
                || !rankedRealClubIds.containsKey(domesticLeagueId)
                || rankedRealClubIds.keySet().stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Le tirage exige cinq championnats distincts, dont celui du club.");
        }

        Set<Long> rankedIds = new HashSet<>();
        for (var ranking : rankedRealClubIds.values()) {
            if (ranking == null) {
                throw new IllegalArgumentException("Il manque un classement de championnat.");
            }
            for (Long clubId : ranking) {
                if (clubId == null || clubId <= 0 || !rankedIds.add(clubId)) {
                    throw new IllegalArgumentException("Les clubs classés doivent être valides et distincts.");
                }
            }
        }

        Map<Long, RealClub> catalog = realClubs.findAllById(rankedIds).stream()
                .collect(Collectors.toMap(RealClub::getId, Function.identity()));
        List<Participant> participants = new ArrayList<>(TEAM_COUNT);
        for (long leagueId : rankedRealClubIds.keySet().stream().sorted().toList()) {
            List<Long> ranking = rankedRealClubIds.get(leagueId);
            int realClubQuota = 5;
            if (leagueId == domesticLeagueId) {
                realClubQuota = includePlayerClub ? 3 : 4;
                if (includePlayerClub) {
                    participants.add(new Participant(leagueId, null));
                }
            }
            if (ranking.size() < realClubQuota) {
                throw new IllegalArgumentException("Classement incomplet pour le championnat " + leagueId + ".");
            }
            for (int position = 0; position < ranking.size(); position++) {
                long clubId = ranking.get(position);
                var club = catalog.get(clubId);
                if (club == null || club.getLeague().getId() != leagueId
                        || !Short.valueOf((short) 1).equals(club.getLeague().getDivisionLevel())) {
                    throw new IllegalArgumentException(
                            "Le club " + clubId + " n'appartient pas à la première division " + leagueId + ".");
                }
                if (position < realClubQuota) {
                    participants.add(new Participant(leagueId, clubId));
                }
            }
        }

        return new Draw(participants, schedule(participants, domesticLeagueId, random));
    }

    private static List<Fixture> schedule(List<Participant> participants, long domesticLeagueId,
                                          RandomGenerator random) {
        var foreignLeagues = new ArrayList<>(participants.stream().map(Participant::leagueId)
                .filter(id -> id != domesticLeagueId).distinct().toList());
        Collections.shuffle(foreignLeagues, random);

        List<Long> leagues = new ArrayList<>(LEAGUE_COUNT);
        leagues.add(domesticLeagueId);
        leagues.addAll(foreignLeagues);
        List<List<Participant>> groups = leagues.stream().<List<Participant>>map(leagueId -> {
            var clubs = new ArrayList<>(participants.stream().filter(p -> p.leagueId() == leagueId).toList());
            Collections.shuffle(clubs, random);
            return clubs;
        }).toList();

        int[] nextSlot = new int[LEAGUE_COUNT];
        List<Participant> left = assignSlots(LEFT_GROUPS, groups, nextSlot);
        List<Participant> right = assignSlots(RIGHT_GROUPS, groups, nextSlot);

        var matchdays = new ArrayList<>(PAIRINGS);
        Collections.shuffle(matchdays, random);
        boolean leftStartsAtHome = random.nextBoolean();
        List<Fixture> fixtures = new ArrayList<>(matchdays.size() * left.size());
        for (int round = 0; round < matchdays.size(); round++) {
            boolean leftAtHome = (round % 2 == 0) == leftStartsAtHome;
            for (int slot = 0; slot < left.size(); slot++) {
                Participant a = left.get(slot);
                Participant b = right.get(matchdays.get(round).get(slot));
                fixtures.add(leftAtHome ? new Fixture(round + 1, a, b) : new Fixture(round + 1, b, a));
            }
        }
        return fixtures;
    }

    private static List<Participant> assignSlots(int[] groupBySlot, List<List<Participant>> groups,
                                                  int[] nextSlot) {
        List<Participant> slots = new ArrayList<>(groupBySlot.length);
        for (int group : groupBySlot) {
            slots.add(groups.get(group).get(nextSlot[group]++));
        }
        return slots;
    }
    /** realClubId est absent uniquement pour le club utilisateur, qui appartient à la carrière. */
    public record Participant(long leagueId, Long realClubId) {
        public boolean playerControlled() {
            return realClubId == null;
        }
    }

    public record Fixture(int round, Participant home, Participant away) {
    }

    public record Draw(List<Participant> participants, List<Fixture> fixtures) {
        public Draw {
            participants = List.copyOf(participants);
            fixtures = List.copyOf(fixtures);
        }
    }
}
