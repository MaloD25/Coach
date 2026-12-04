package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.RealClubRosterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

@Service
public class CareerOpponentRosterService {

    private final RealClubRosterRepository catalog;
    private final CareerOpponentRosterRepository snapshots;

    CareerOpponentRosterService(RealClubRosterRepository catalog, CareerOpponentRosterRepository snapshots) {
        this.catalog = catalog;
        this.snapshots = snapshots;
    }

    @Transactional
    public List<Long> createTeams(long seasonId, List<Long> realClubIds) {
        var clubIds = List.copyOf(realClubIds);
        if (clubIds.isEmpty()) {
            return List.of();
        }
        if (clubIds.stream().anyMatch(id -> id <= 0) || new HashSet<>(clubIds).size() != clubIds.size()) {
            throw new IllegalArgumentException("Les identifiants des clubs adverses doivent être valides et distincts.");
        }

        // Le même verrou que pour la création de saison protège les snapshots partagés entre saisons.
        long careerClubId = snapshots.lockCareerForSeason(seasonId)
                .orElseThrow(() -> new IllegalArgumentException("Saison de carrière inconnue."));
        var existing = new HashSet<>(snapshots.findSnapshotClubIds(careerClubId, clubIds));
        var missing = clubIds.stream().filter(id -> !existing.contains(id)).toList();
        if (!missing.isEmpty()) {
            var rosters = catalog.findByClubIds(missing);
            if (rosters.size() != missing.size()) {
                throw new IllegalArgumentException("Club réel inconnu dans le catalogue.");
            }
            for (var roster : rosters) {
                if (!roster.canFieldEleven()) {
                    throw new IllegalArgumentException("Effectif insuffisant pour le club réel " + roster.clubId() + ".");
                }
            }
            snapshots.insertSnapshots(careerClubId, rosters);
        }
        return snapshots.attachTeams(seasonId, careerClubId, clubIds);
    }

    @Transactional(readOnly = true)
    public Map<Long, List<SnapshotPlayer>> findPlayersByTeamIds(long careerClubId, Collection<Long> teamIds) {
        return teamIds.isEmpty() ? Map.of() : snapshots.findPlayersByTeamIds(careerClubId, teamIds);
    }

    public record SnapshotPlayer(long snapshotPlayerId, long catalogPlayerId, String name,
                                 String naturalPosition, short overallRating, Long catalogClubLogoId) {
        public SnapshotPlayer(long snapshotPlayerId, long catalogPlayerId, String name,
                              String naturalPosition, short overallRating) {
            this(snapshotPlayerId, catalogPlayerId, name, naturalPosition, overallRating, null);
        }
    }
}
