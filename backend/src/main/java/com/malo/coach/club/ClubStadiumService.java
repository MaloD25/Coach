package com.malo.coach.club;

import com.malo.coach.club.ClubEconomyService.InsufficientFundsException;
import com.malo.coach.club.ClubEconomyService.Source;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClubStadiumService {
    private final ClubRepository clubs;
    private final ClubEconomyService economy;

    public ClubStadiumService(ClubRepository clubs, ClubEconomyService economy) {
        this.clubs = clubs;
        this.economy = economy;
    }

    @Transactional(readOnly = true)
    public StadiumResponse get(String email) {
        return StadiumResponse.from(clubs.findByOwner_Email(email).orElseThrow(ClubStadiumService::missingClub));
    }

    @Transactional
    public StadiumResponse buyUpgrade(String email, int targetLevel) {
        var target = StadiumCatalog.at(targetLevel);
        if (target == null || targetLevel == 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le niveau cible doit être compris entre 2 et 5.");
        }
        var club = clubs.findByOwnerEmailForUpdate(email).orElseThrow(ClubStadiumService::missingClub);
        int current = club.getStadiumLevel();
        if (targetLevel == current) {
            return StadiumResponse.from(club);
        }
        if (targetLevel != current + 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul le niveau de stade suivant peut être acheté.");
        }
        try {
            if (!economy.debit(club, Source.STADIUM_UPGRADE, targetLevel, target.price())) {
                throw new IllegalStateException("Le paiement enregistré ne correspond pas au niveau du stade.");
            }
        } catch (InsufficientFundsException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solde de Moskitos insuffisant.", error);
        }
        club.upgradeStadiumTo(targetLevel);
        return StadiumResponse.from(club);
    }

    private static ResponseStatusException missingClub() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Club introuvable.");
    }

    public record StadiumResponse(String stadiumName, StadiumCatalog.Level current,
            StadiumCatalog.Level nextUpgrade, long balance) {
        private static StadiumResponse from(Club club) {
            int level = club.getStadiumLevel();
            return new StadiumResponse(club.getStadiumName(), StadiumCatalog.at(level),
                    StadiumCatalog.at(level + 1), club.getBalance());
        }
    }
}
