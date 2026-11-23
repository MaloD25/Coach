
package com.malo.coach.club;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.malo.coach.club.ClubLineupRepository.LineupSlot;

@Service
public class ClubLineupService {

    private final ClubRepository clubRepository;
    private final ClubLineupRepository lineupRepository;

    public ClubLineupService(
            ClubRepository clubRepository,
            ClubLineupRepository lineupRepository) {
        this.clubRepository = clubRepository;
        this.lineupRepository = lineupRepository;
    }

    @Transactional
    public void saveMyLineup(String email, List<LineupSlot> slots) {

        // Une formation complète contient exactement 11 emplacements.
        if (slots == null || slots.size() != 11) {
            throw new IllegalArgumentException(
                    "La composition doit contenir exactement 11 titulaires.");
        }

        Set<Integer> usedSlots = new HashSet<>();
        Set<Long> playerIds = new HashSet<>();

        for (LineupSlot slot : slots) {

            if (slot == null
                    || slot.slotIndex() < 0
                    || slot.slotIndex() > 10
                    || slot.playerId() <= 0
                    || !usedSlots.add(slot.slotIndex())
                    || !playerIds.add(slot.playerId())) {

                throw new IllegalArgumentException(
                        "La composition contient des emplacements ou joueurs invalides.");
            }
        }

        // Identifier le club de l'utilisateur connecté.
        Club club = clubRepository.findByOwner_Email(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("Club introuvable."));

        // Tous les titulaires doivent appartenir au club.
        if (!clubRepository.findSquadPlayerIds(club.getId())
                .containsAll(playerIds)) {

            throw new IllegalArgumentException(
                    "Un joueur sélectionné n'appartient pas au club.");
        }

        lineupRepository.replaceClubLineup(club.getId(), slots);
    }
}
