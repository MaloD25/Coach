package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ClubService {

    private final ClubRepository clubRepository;
    private final UserRepository userRepository;

    public ClubService(
            ClubRepository clubRepository,
            UserRepository userRepository) {

        this.clubRepository = clubRepository;
        this.userRepository = userRepository;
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
                request.primaryColor().toUpperCase(),
                request.secondaryColor().toUpperCase(),
                request.detailColor().toUpperCase());

        // 4. Enregistrer le club
        return clubRepository.save(club);
    }

    @Transactional(readOnly = true)
    public Optional<Club> getMyClub(String authenticatedEmail) {

        return clubRepository.findByOwner_Email(authenticatedEmail);
    }

}