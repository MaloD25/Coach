package com.malo.coach.club;

import com.malo.coach.club.ClubEconomyService.InsufficientFundsException;
import com.malo.coach.club.ClubEconomyService.Source;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class ClubKitService {
    private final ClubRepository clubs;
    private final ClubEconomyService economy;

    ClubKitService(ClubRepository clubs, ClubEconomyService economy) {
        this.clubs = clubs;
        this.economy = economy;
    }

    @Transactional(readOnly = true)
    public KitCollection get(String email) {
        return KitCollection.from(clubs.findWithKitsByOwner_Email(email).orElseThrow(ClubKitService::missingClub));
    }

    @Transactional
    public KitCollection buy(String email, String modelId, KitPalette palette) {
        var model = KitCatalog.find(modelId).orElseThrow(ClubKitService::unknownModel);
        var club = clubs.findByOwnerEmailForUpdate(email).orElseThrow(ClubKitService::missingClub);
        if (club.ownsKit(modelId)) {
            return KitCollection.from(club);
        }
        try {
            if (model.price() > 0 && !economy.debit(club, Source.KIT_PURCHASE, model.purchaseSourceId(), model.price())) {
                throw new IllegalStateException("Le paiement enregistré ne correspond pas à un maillot possédé.");
            }
        } catch (InsufficientFundsException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solde de Moskitos insuffisant.", error);
        }
        club.addKit(modelId, palette.normalized());
        return KitCollection.from(club);
    }

    @Transactional
    public KitCollection activate(String email, String modelId) {
        var club = clubs.findByOwnerEmailForUpdate(email).orElseThrow(ClubKitService::missingClub);
        if (!club.ownsKit(modelId)) {
            if (KitCatalog.find(modelId).isEmpty()) {
                throw unknownModel();
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce modèle de maillot n’appartient pas au club.");
        }
        club.activateKit(modelId);
        return KitCollection.from(club);
    }

    private static ResponseStatusException missingClub() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Club introuvable.");
    }

    private static ResponseStatusException unknownModel() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Modèle de maillot inconnu.");
    }

    record OwnedKit(String modelId, KitPalette palette) {
    }

    record KitCollection(List<OwnedKit> owned, String activeModelId, long balance) {
        private static KitCollection from(Club club) {
            var owned = club.getKits().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .map(entry -> new OwnedKit(entry.getKey(), entry.getValue()))
                    .toList();
            return new KitCollection(owned, club.getHomeKitId(), club.getBalance());
        }
    }
}
