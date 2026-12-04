package com.malo.coach.calendar;

import com.malo.coach.calendar.CareerOpponentLineupService.Lineup;
import com.malo.coach.club.TeamStrengthCalculator.TeamStrength;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

@Service
class CareerOpponentMatchService {
    private final CareerOpponentRosterService rosters;
    private final CareerOpponentLineupService lineups;

    CareerOpponentMatchService(CareerOpponentRosterService rosters, CareerOpponentLineupService lineups) {
        this.rosters = rosters;
        this.lineups = lineups;
    }

    Map<Long, Lineup> load(long clubId, Collection<Long> realTeams) {
        var snapshots = rosters.findPlayersByTeamIds(clubId, realTeams);
        Map<Long, Lineup> opponents = new HashMap<>();
        for (long teamId : realTeams) {
            var snapshot = snapshots.get(teamId);
            if (snapshot == null) {
                throw new IllegalStateException("Effectif réel sauvegardé introuvable pour l'équipe " + teamId + ".");
            }
            opponents.put(teamId, lineups.select(snapshot));
        }
        return opponents;
    }

    static Rating rating(Map<Long, Lineup> realLineups, long teamId, String name) {
        var lineup = realLineups.get(teamId);
        if (lineup != null) {
            return new Rating(lineup.effectiveStrength(), lineup.averageOriginalRating());
        }
        int pilotRating = PilotOpponentCatalog.ratingFor(name);
        return new Rating(pilotRating, pilotRating);
    }

    record Rating(double effective, double original) {
        static Rating of(TeamStrength strength) {
            double original = strength.players().stream().mapToInt(player -> player.baseRating())
                    .average().orElseThrow();
            return new Rating(strength.averageRating(), original);
        }
    }

    record Comparison(double ownOriginal, double opponentOriginal) {
        boolean isUpset(boolean wonOnScore) {
            return wonOnScore && opponentOriginal - ownOriginal >= 5;
        }
    }
}
