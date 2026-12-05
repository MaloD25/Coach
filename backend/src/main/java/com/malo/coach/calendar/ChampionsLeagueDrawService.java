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
    private static final int ROUND_COUNT = 6;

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

        return new Draw(participants, schedule(participants, random));
    }

    private static List<Fixture> schedule(List<Participant> participants, RandomGenerator random) {
        List<Participant> shuffled = new ArrayList<>(participants);
        Collections.shuffle(shuffled, random);
        int groupSize = TEAM_COUNT / 2;
        List<Fixture> fixtures = new ArrayList<>(ROUND_COUNT * groupSize);
        for (int round = 0; round < ROUND_COUNT; round++) {
            for (int slot = 0; slot < groupSize; slot++) {
                Participant left = shuffled.get(slot);
                Participant right = shuffled.get(groupSize + (slot + round) % groupSize);
                // Chaque décalage donne un appariement inédit. Alterner le domicile équilibre les deux groupes.
                fixtures.add(round % 2 == 0 ? new Fixture(round + 1, left, right)
                        : new Fixture(round + 1, right, left));
            }
        }
        return fixtures;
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
