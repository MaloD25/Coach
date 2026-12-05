package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.player.PlayerRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class ClubService {
    private final ClubRepository clubRepository;
    private final UserRepository userRepository;
    private final PlayerRepository playerRepository;
    private final StarterSquadDraw starterSquadDraw = new StarterSquadDraw();

    public ClubService(
            ClubRepository clubRepository,
            UserRepository userRepository,
            PlayerRepository playerRepository) {
        this.clubRepository = clubRepository;
        this.userRepository = userRepository;
        this.playerRepository = playerRepository;
    }

    @Transactional
    public Club createClub(
            String authenticatedEmail,
            CreateClubRequest request) {

        // 1. Retrouver l'utilisateur authentifié
        User owner = userRepository
                .findByEmail(authenticatedEmail)
                .orElseThrow(() -> new IllegalStateException(
                        "Utilisateur authentifié introuvable"));

        // 2. Vérifier qu'il ne possède pas déjà un club
        if (clubRepository.existsByOwner_Id(owner.getId())) {
            throw new ClubAlreadyExistsException();
        }

        // 3. Construire le nouveau club

        Club club = new Club(
                owner,
                request.name().trim(),
                request.stadiumName().trim(),
                request.city().trim(),
                request.country().trim());

        String supportersName = request.supportersName();

        if (supportersName != null) {
            supportersName = supportersName.trim();

            if (supportersName.isEmpty()) {
                supportersName = null;
            }
        }

        club.customize(
                supportersName,
                request.logoId(),
                request.homeKitId(),
                request.primaryColor(),
                request.secondaryColor(),
                request.detailColor());
        club.chooseEuropeanCompetition(request.europeanChoice());

        // Tirer l'effectif avant d'enregistrer le club.
        starterSquadDraw.draw(
                playerRepository.findAllByRealClub_League_DivisionLevel((short) 1),
                ThreadLocalRandom.current()).forEach(club::addSquadPlayer);

        return clubRepository.save(club);
    }

    @Transactional(readOnly = true)
    public Optional<Club> getMyClub(String authenticatedEmail) {

        return clubRepository.findWithKitsByOwner_Email(authenticatedEmail);
    }

    @Transactional(readOnly = true)
    public Optional<List<SquadPlayerResponse>> getMySquad(String authenticatedEmail) {
        return clubRepository.findWithSquadPlayersByOwner_Email(authenticatedEmail)
                .map(club -> club.getSquadPlayers().stream()
                        .map(SquadPlayerResponse::from)
                        .sorted(java.util.Comparator
                                .comparing(SquadPlayerResponse::name)
                                .thenComparing(SquadPlayerResponse::id))
                        .toList());
    }
}
