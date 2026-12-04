package com.malo.coach.catalog.player;

import com.malo.coach.catalog.organization.ClubLogoReference;

import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.malo.coach.catalog.organization.RealClub;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlayerService {

    private final PlayerRepository playerRepository;

    public PlayerService(PlayerRepository playerRepository) {
        this.playerRepository = playerRepository;
    }

    @Transactional(readOnly = true)
    public List<PlayerResponse> getAllPlayers() {
        return playerRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PlayerResponse getPlayerById(Long id) {
        Player player = playerRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Joueur introuvable avec l'id : " + id
            ));

        return toResponse(player);
    }

    private PlayerResponse toResponse(Player player) {

        RealClub club = player.getRealClub();

        String clubName = club != null
                ? club.getName()
                : null;

        String leagueName = club != null && club.getLeague() != null
                ? club.getLeague().getName()
                : null;

        String nationality = player.getNationality();
        if (nationality != null) {
            nationality = nationality.strip();
            if (nationality.isEmpty() || "Inconnue".equalsIgnoreCase(nationality)) {
                nationality = null;
            }
        }

        return new PlayerResponse(
                player.getId(),
                player.getName(),
                player.getPosition(),
                Set.copyOf(player.getSecondaryPositions()),
                player.getOverallRating(),
                player.getCardTier(),
                nationality,
                clubName,
                leagueName,
                player.getShooting(),
                player.getDribbling(),
                player.getDefending(),
                player.getPace(),
                player.getPassing(),
                player.getPhysical(),
                ClubLogoReference.from(club)
        );
    }
}
