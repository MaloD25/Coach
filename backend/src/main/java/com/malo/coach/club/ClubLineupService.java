
package com.malo.coach.club;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.malo.coach.club.ClubLineupRepository.LineupSlot;

@Service
public class ClubLineupService {

    private final ClubRepository clubRepository;
    private final ClubLineupRepository lineupRepository;
    private final ClubService clubService;

    public ClubLineupService(
            ClubRepository clubRepository,
            ClubLineupRepository lineupRepository,
            ClubService clubService) {

        this.clubRepository = clubRepository;
        this.lineupRepository = lineupRepository;
        this.clubService = clubService;
    }

    @Transactional
    public List<LineupSlot> getOrInitializeMyLineup(String email) {

        Club club = clubRepository.findByOwnerEmailForUpdate(email)
                .orElseThrow(() -> new IllegalArgumentException("Club introuvable."));

        // 1. Chercher une composition déjà enregistrée.
        List<LineupSlot> saved = lineupRepository.findByClubId(club.getId());

        if (saved.size() == LineupFormation.POSITIONS.size()) {
            return saved;
        }

        // Ne pas écraser silencieusement une composition partielle.
        if (!saved.isEmpty()) {
            throw new IllegalStateException(
                    "La composition enregistrée est incomplète.");
        }

        // 2. Récupérer l'effectif existant.
        List<SquadPlayerResponse> squad = clubService.getMySquad(email)
                .orElseThrow(() -> new IllegalStateException("Effectif introuvable."));

        // 3. Réutiliser la sélection automatique existante.
        var selection = DefaultLineupSelector.select(squad);

        // 4. Associer chaque titulaire à un emplacement.
        List<LineupSlot> slots = IntStream
                .range(0, selection.starters().size())
                .mapToObj(index -> new LineupSlot(
                        index,
                        selection.starters().get(index).id()))
                .toList();

        // 5. Enregistrer la composition initiale.
        lineupRepository.replaceClubLineup(club.getId(), slots);

        return slots;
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
        Club club = clubRepository.findByOwnerEmailForUpdate(email)
                .orElseThrow(() -> new IllegalArgumentException("Club introuvable."));

        // Tous les titulaires doivent appartenir au club.
        if (!clubRepository.findSquadPlayerIds(club.getId())
                .containsAll(playerIds)) {

            throw new IllegalArgumentException(
                    "Un joueur sélectionné n'appartient pas au club.");
        }

        // Récupérer le poste réel de chaque joueur.
        List<SquadPlayerResponse> squad = clubService.getMySquad(email)
                .orElseThrow(() -> new IllegalStateException("Effectif introuvable."));

        Map<Long, String> positionsById = squad.stream()
                .collect(Collectors.toMap(
                        SquadPlayerResponse::id,
                        SquadPlayerResponse::position));

        // Vérifier les emplacements réservés au gardien.
        for (LineupSlot slot : slots) {

            String position = positionsById.get(slot.playerId());

            if (position == null) {
                throw new IllegalArgumentException(
                        "Joueur introuvable dans l'effectif.");
            }

            boolean goalkeeperSlot = slot.slotIndex() == 10;
            boolean goalkeeperPlayer = position.equals("G");

            if (goalkeeperSlot != goalkeeperPlayer) {
                throw new IllegalArgumentException(
                        "Le gardien doit occuper l'emplacement 10.");
            }
        }

        lineupRepository.replaceClubLineup(club.getId(), slots);
    }
}
