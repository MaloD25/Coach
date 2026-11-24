
package com.malo.coach.club;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClubMatchConfigurationService {

    private final ClubRepository clubs;

    public ClubMatchConfigurationService(ClubRepository clubs) {
        this.clubs = clubs;
    }

    @Transactional(readOnly = true)
    public MatchConfiguration getConfiguration(String email) {

        Club club = clubs.findByOwner_Email(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Club introuvable."));

        return toResponse(club);
    }

    @Transactional
    public MatchConfiguration updateConfiguration(
            String email,
            MatchConfiguration request) {

        if (request == null
                || request.formationCode() == null
                || request.tacticCode() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La formation et la tactique sont obligatoires.");
        }

        Club club = clubs.findByOwnerEmailForUpdate(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Club introuvable."));

        // Le changement de formation sera activé lorsque
        // les emplacements du onze seront adaptables.
        if (club.getFormationCode() != request.formationCode()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Le changement de formation n'est pas encore disponible.");
        }

        club.changeMatchConfiguration(
                request.formationCode(),
                request.tacticCode());

        return toResponse(club);
    }

    private MatchConfiguration toResponse(Club club) {
        return new MatchConfiguration(
                club.getFormationCode(),
                club.getTacticCode());
    }

    public record MatchConfiguration(
            FormationCode formationCode,
            TacticCode tacticCode) {
    }
}
