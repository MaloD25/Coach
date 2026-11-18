package com.malo.coach.pack;

import com.malo.coach.catalog.player.Player;
import com.malo.coach.club.ClubRepository;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PackConfirmationService {

    private final ClubRepository clubs;
    private final PackOpeningRepository openings;
    private final PackRecruitment recruitment = new PackRecruitment();

    PackConfirmationService(ClubRepository clubs, PackOpeningRepository openings) {
        this.clubs = clubs;
        this.openings = openings;
    }

    @Transactional
    public Result confirm(String email, long packNumber, Request request) {
        var club = clubs.findByOwnerEmailForUpdate(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Club introuvable."));

        var opening = openings.findByClub_IdAndPackNumber(club.getId(), packNumber)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Pack ouvert introuvable."));

        if (opening.isConfirmed()) {
            var saved = opening.getConfirmedPlan();
            boolean sameChoices =
                    saved.recruitIds().equals(request.recruitIds().stream().sorted().toList())
                    && saved.departureIds().equals(request.departureIds().stream().sorted().toList());

            if (!sameChoices) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Ce pack a déjà été confirmé avec d'autres choix.");
            }

            return toResult(opening);
        }

        var cards = opening.getCards();
        Set<Long> packPlayerIds = cards.stream()
                .map(Player::getId)
                .collect(Collectors.toSet());

        PackRecruitment.Plan plan;

        try {
            plan = recruitment.plan(
                    packPlayerIds,
                    clubs.findSquadPlayerIds(club.getId()),
                    request.recruitIds(),
                    request.departureIds());
        } catch (IllegalArgumentException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage());
        } catch (IllegalStateException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, error.getMessage());
        }

        var recruits = cards.stream()
                .filter(player -> plan.recruitIds().contains(player.getId()))
                .toList();

        club.applyPackRecruitment(Set.copyOf(plan.departureIds()), recruits);
        opening.markConfirmed(Instant.now().truncatedTo(ChronoUnit.MICROS), plan);

        return toResult(opening);
    }

    private Result toResult(PackOpening opening) {
        var plan = opening.getConfirmedPlan();

        return new Result(
                opening.getPackNumber(),
                opening.getConfirmedAt(),
                plan.recruitIds(),
                plan.departureIds(),
                plan.finalSquadSize());
    }

    public record Request(
            @NotNull @Size(max = 5) List<@NotNull @Positive Long> recruitIds,
            @NotNull @Size(max = 5) List<@NotNull @Positive Long> departureIds) {
    }

    public record Result(
            long packNumber,
            Instant confirmedAt,
            List<Long> recruitIds,
            List<Long> departureIds,
            int finalSquadSize) {
    }
}