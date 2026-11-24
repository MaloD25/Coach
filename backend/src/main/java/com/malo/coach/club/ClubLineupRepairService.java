
package com.malo.coach.club;

import com.malo.coach.catalog.player.Player;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ClubLineupRepairService {

    private final ClubRepository clubs;
    private final ClubLineupRepository lineups;

    public ClubLineupRepairService(
            ClubRepository clubs,
            ClubLineupRepository lineups) {
        this.clubs = clubs;
        this.lineups = lineups;
    }

    @Transactional
    public void repairAfterSquadChange(long clubId) {

        List<LineupSlot> saved = lineups.findByClubId(clubId);

        // Aucun onze enregistré : l'initialisation normale
        // s'en chargera lors du prochain accès à Effectif.
        if (saved.isEmpty()) {
            return;
        }

        Club club = clubs.findById(clubId)
                .orElseThrow(() -> new IllegalStateException(
                        "Club introuvable."));

        Map<Long, Player> squad = club.getSquadPlayers()
                .stream()
                .collect(Collectors.toMap(
                        Player::getId,
                        Function.identity()));

        if (squad.size() < LineupFormation.POSITIONS.size()) {
            throw new IllegalStateException(
                    "L'effectif ne contient plus assez de joueurs.");
        }

        Map<Integer, Long> starters = new HashMap<>();
        Set<Long> usedIds = new HashSet<>();

        // Conserver chaque titulaire encore présent au club.
        for (LineupSlot slot : saved) {

            int index = slot.slotIndex();

            if (index < 0 || index >= LineupFormation.POSITIONS.size()) {
                throw new IllegalStateException(
                        "Emplacement de composition invalide.");
            }

            Player player = squad.get(slot.playerId());

            // Le joueur a quitté le club : sa place sera complétée.
            if (player == null) {
                continue;
            }

            boolean goalkeeperSlot = index == 10;
            boolean goalkeeper = "G".equals(player.getPosition());

            if (goalkeeperSlot != goalkeeper) {
                throw new IllegalStateException(
                        "La position du gardien est invalide.");
            }

            if (starters.putIfAbsent(index, player.getId()) != null
                    || !usedIds.add(player.getId())) {
                throw new IllegalStateException(
                        "La composition contient des doublons.");
            }
        }

        // Rien à réparer : aucune écriture inutile en base.
        if (starters.size() == LineupFormation.POSITIONS.size()) {
            return;
        }

        List<Player> available = new ArrayList<>(squad.values());
        available.removeIf(player -> usedIds.contains(player.getId()));

        for (int index = 0;
                index < LineupFormation.POSITIONS.size();
                index++) {

            if (starters.containsKey(index)) {
                continue;
            }

            String wantedPosition =
                    LineupFormation.POSITIONS.get(index);

            Player replacement = chooseReplacement(
                    available,
                    wantedPosition);

            starters.put(index, replacement.getId());
            available.remove(replacement);
        }

        List<LineupSlot> repaired = new ArrayList<>();

        for (int index = 0;
                index < LineupFormation.POSITIONS.size();
                index++) {

            repaired.add(new LineupSlot(
                    index,
                    starters.get(index)));
        }

        lineups.replaceClubLineup(clubId, repaired);
    }

    private static Player chooseReplacement(
            List<Player> available,
            String wantedPosition) {

        return available.stream()
                .filter(player ->
                        compatible(player.getPosition(), wantedPosition))
                .min(
                        Comparator
                                .comparingInt((Player player) ->
                                        priority(
                                                player.getPosition(),
                                                wantedPosition))
                                .thenComparing(
                                        Comparator.comparingInt(
                                                (Player player) ->
                                                        player.getOverallRating()
                                        ).reversed())
                                .thenComparing(Player::getId))
                .orElseThrow(() -> new IllegalStateException(
                        "Impossible de compléter le onze : "
                                + "aucun joueur compatible disponible."));
    }

    private static boolean compatible(
            String playerPosition,
            String wantedPosition) {

        if ("G".equals(wantedPosition)) {
            return "G".equals(playerPosition);
        }

        return !"G".equals(playerPosition);
    }

    private static int priority(
            String playerPosition,
            String wantedPosition) {

        if (playerPosition.equals(wantedPosition)) {
            return 0;
        }

        if (sameGroup(playerPosition, wantedPosition)) {
            return 1;
        }

        return 2;
    }

    private static boolean sameGroup(String first, String second) {
        return positionGroup(first) == positionGroup(second);
    }

    private static int positionGroup(String position) {
        return switch (position) {
            case "G" -> 0;
            case "DG", "DC", "DD" -> 1;
            case "MDC", "MC", "MOC" -> 2;
            case "AG", "BU", "AD" -> 3;
            default -> throw new IllegalArgumentException(
                    "Poste inconnu : " + position);
        };
    }
}
