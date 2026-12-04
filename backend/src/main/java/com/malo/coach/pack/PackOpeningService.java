package com.malo.coach.pack;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.catalog.organization.ClubLogoReference;
import com.malo.coach.catalog.player.PlayerRepository;
import com.malo.coach.club.ClubRepository;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.temporal.ChronoUnit;

@Service
public class PackOpeningService {

        private final ClubRepository clubs;
        private final PlayerRepository players;
        private final PackOpeningRepository openings;
        private final PackDraw draw = new PackDraw();

        PackOpeningService(
                        ClubRepository clubs,
                        PlayerRepository players,
                        PackOpeningRepository openings) {
                this.clubs = clubs;
                this.players = players;
                this.openings = openings;
        }

        @Transactional
        public Result open(String email, long packNumber) {
                Long clubId;
                var club = clubs.findByOwnerEmailForUpdate(email)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "Club introuvable."));
                clubId = club.getId();

                var existing = openings.findByClub_IdAndPackNumber(clubId, packNumber);
                if (existing.isPresent()) {
                        return toResult(existing.get());
                }

                var latest = openings.findFirstByClub_IdOrderByPackNumberDesc(clubId);
                long expectedNumber = latest.map(PackOpening::getNextPackNumber).orElse(1L);

                if (packNumber != expectedNumber) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT, "Ce numéro ne correspond pas au prochain pack.");
                }

                Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
                PackStock stock = PackAvailabilityService.currentStock(club, latest, now);

                if (stock.availablePacks() == 0) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT, "Aucun pack n'est disponible.");
                }

                var cards = draw.draw(
                                players.findAllByRealClub_League_DivisionLevel((short) 1),
                                clubs.findSquadPlayerIds(clubId),
                                ThreadLocalRandom.current()).orElseThrow(
                                                () -> new ResponseStatusException(
                                                                HttpStatus.CONFLICT,
                                                                "Il reste moins de cinq recrues dans le catalogue."));

                PackStock stockAfterOpening = stock.consume(now);

                return toResult(openings.save(
                                new PackOpening(club, now, packNumber, cards, stockAfterOpening)));
        }

        @Transactional(readOnly = true)
        public Result getOpening(String email, long packNumber) {
                return clubs.findByOwner_Email(email)
                                .flatMap(club -> openings.findByClub_IdAndPackNumber(club.getId(), packNumber))
                                .map(this::toResult)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "Pack ouvert introuvable."));
        }

        private Result toResult(PackOpening opening) {
                var cards = opening.getCards().stream()
                                .map(player -> new Card(
                                                player.getId(),
                                                player.getName(),
                                                player.getPosition(),
                                                player.getOverallRating(),
                                                player.getCardTier(),
                                                ClubLogoReference.from(player.getRealClub())))
                                .toList();

                return new Result(
                                opening.getPackNumber(), opening.getOpenedAt(), cards, opening.isConfirmed());
        }

            public record Result(
            long packNumber, Instant openedAt, List<Card> cards, boolean confirmed) {
    }

        public record Card(
                        Long id, String name, String position, short overallRating, CardTier cardTier, Long clubLogoId) {
        }
}
