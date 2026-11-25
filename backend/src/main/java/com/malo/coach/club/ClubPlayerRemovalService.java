
package com.malo.coach.club;

import com.malo.coach.catalog.player.Player;

import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClubPlayerRemovalService {

    private final ClubRepository clubs;
    private final ClubLineupRepairService lineupRepair;

    public ClubPlayerRemovalService(
            ClubRepository clubs,
            ClubLineupRepairService lineupRepair) {

        this.clubs = clubs;
        this.lineupRepair = lineupRepair;
    }

    @Transactional
    public void removePlayer(String ownerEmail, long playerId) {

        if (playerId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Identifiant du joueur invalide.");
        }

        // 1. Vérifier que le club appartient à l'utilisateur.
        Club club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Club introuvable."));

        Set<Player> squad = club.getSquadPlayers();

        // 2. Vérifier que le joueur appartient au club.
        Player player = squad.stream()
                .filter(candidate ->
                        candidate.getId() != null
                        && candidate.getId() == playerId)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Joueur introuvable dans l'effectif."));

        // 3. Conserver au moins 11 joueurs.
        if (squad.size() <= 11) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Le club doit conserver au moins 11 joueurs.");
        }

        // 4. Empêcher le départ du dernier gardien.
        long goalkeeperCount = squad.stream()
                .filter(candidate ->
                        "G".equals(candidate.getPosition()))
                .count();

        if ("G".equals(player.getPosition())
                && goalkeeperCount <= 1) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Impossible de retirer le dernier gardien.");
        }

        // 5. Retirer le joueur du club, pas du catalogue.
        club.applyPackRecruitment(
                Set.of(playerId),
                List.of());

        // 6. Enregistrer la suppression de l'association.
        clubs.flush();

        // 7. Réparer le onze si le joueur était titulaire.
        try {
            lineupRepair.repairAfterSquadChange(club.getId());

        } catch (IllegalStateException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    exception.getMessage(),
                    exception);
        }
    }
}
