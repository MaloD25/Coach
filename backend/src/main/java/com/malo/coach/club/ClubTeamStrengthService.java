
package com.malo.coach.club;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClubTeamStrengthService {

    private final ClubService clubService;
    private final ClubLineupService lineupService;
    private final ClubMatchConfigurationService configurationService;

    public ClubTeamStrengthService(
            ClubService clubService,
            ClubLineupService lineupService,
            ClubMatchConfigurationService configurationService) {

        this.clubService = clubService;
        this.lineupService = lineupService;
        this.configurationService = configurationService;
    }

    @Transactional
    public TeamStrengthCalculator.TeamStrength calculateForClub(
            String ownerEmail) {

        // 1. Récupérer le onze enregistré.
        var lineup = lineupService.getOrInitializeMyLineup(
                ownerEmail);

        // 2. Récupérer la formation choisie.
        var configuration = configurationService
                .getConfiguration(ownerEmail);

        // 3. Récupérer les vrais joueurs du club.
        var squad = clubService.getMySquad(ownerEmail)
                .orElseThrow(() -> new IllegalStateException(
                        "Effectif du club introuvable."));

        // 4. Indexer les joueurs par identifiant.
        Map<Long, SquadPlayerResponse> playersById =
                squad.stream()
                        .collect(Collectors.toMap(
                                SquadPlayerResponse::id,
                                Function.identity()));

        // 5. Associer chaque titulaire à sa vraie note.
        var starters = lineup.stream()
                .map(slot -> {

                    var player = playersById.get(
                            slot.playerId());

                    if (player == null) {
                        throw new IllegalStateException(
                                "Un titulaire n'appartient pas à l'effectif.");
                    }

                    return new TeamStrengthCalculator.Starter(
                            slot.slotIndex(),
                            slot.playerId(),
                            player.position(),
                            player.overallRating());
                })
                .toList();

        // 6. Calculer la puissance globale.
        return TeamStrengthCalculator.calculate(
                configuration.formationCode(),
                starters);
    }
}
