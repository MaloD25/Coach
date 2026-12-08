package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.Optional;

import com.malo.coach.club.ClubRepository;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class SportingSeasonProgressService {
    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final SportingRoundRepository rounds;
    private final NationalCupRoundService cup;
    private final ChampionsLeaguePlayService european;

    SportingSeasonProgressService(ClubRepository clubs, CareerCalendarRepository calendar, SportingRoundRepository rounds,
            NationalCupRoundService cup, ChampionsLeaguePlayService european) {
        this.clubs = clubs;
        this.calendar = calendar;
        this.rounds = rounds;
        this.cup = cup;
        this.european = european;
    }

    // Une commande règle au plus un tour neutre. L'appelant peut reprendre sur la frontière retournée.
    @Transactional
    Progress advance(String ownerEmail, long seasonId) {
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(CareerMatchSimulationService.MatchNotFoundException::new);
        var season = calendar.findLatestSeason(club.getId())
                .filter(latest -> latest.id() == seasonId && latest.format().full())
                .orElseThrow(() -> new IllegalArgumentException("Saison complète courante introuvable pour ce club."));
        return advance(ownerEmail, club.getId(), season, null);
    }

    @Transactional(readOnly = true)
    Boundary boundary(String ownerEmail, long seasonId) {
        var club = clubs.findByOwner_Email(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return boundary(currentFullSeason(club.getId(), seasonId));
    }

    @Transactional
    Progress advanceExpected(String ownerEmail, long seasonId, long competitionId, int number) {
        if (competitionId <= 0 || number <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Compétition et tour positifs requis.");
        }
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return advance(ownerEmail, club.getId(), currentFullSeason(club.getId(), seasonId),
                new RoundKey(competitionId, number));
    }

    @Transactional
    boolean advanceAfterMatch(String ownerEmail, long matchId) {
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail).orElse(null);
        if (club == null) return false;
        long clubId = club.getId();
        var season = calendar.findLatestSeason(clubId).filter(latest -> latest.format().full()).orElse(null);
        if (season == null) return false;

        var round = rounds.next(season.id()).orElse(null);
        if (round == null || round.playerMatch() != null || calendar.findFirstPlayerMatch(season.id()).isEmpty()) {
            return false;
        }
        var match = calendar.findCompletedPlayerMatch(clubId, season.id(), matchId).orElse(null);
        if (match == null || !calendar.isLatestCompletedPlayerMatch(clubId, match.scheduledOn(), matchId)) return false;

        validateRound(round, season);
        settleNeutralRound(ownerEmail, clubId, season.id(), round);
        return true;
    }

    private CareerCalendarRepository.SeasonIdentity currentFullSeason(long clubId, long seasonId) {
        return calendar.findLatestSeason(clubId).filter(latest -> latest.id() == seasonId && latest.format().full())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Saison complète courante introuvable."));
    }

    private Boundary boundary(CareerCalendarRepository.SeasonIdentity season) {
        return rounds.next(season.id()).map(round -> {
            validateRound(round, season);
            return new Boundary(round.playerMatch() == null ? State.NEUTRAL_ROUND_READY : State.PLAYER_MATCH_READY,
                    round.date(), round.playerMatch(), round.competition(), round.number());
        }).orElseGet(() -> {
            requireCompleted(season.id());
            return new Boundary(State.FINISHED, null, null, null, null);
        });
    }

    Optional<CareerMatch> nextPlayerMatch(CareerCalendarRepository.SeasonIdentity season) {
        if (!season.format().full()) return calendar.findFirstPlayerMatch(season.id());
        var next = boundary(season);
        if (next.state() != State.PLAYER_MATCH_READY) return Optional.empty();
        return calendar.findFirstPlayerMatch(season.id()).filter(match -> next.matchId().equals(match.matchId()));
    }

    private Progress advance(String ownerEmail, long clubId, CareerCalendarRepository.SeasonIdentity season,
            RoundKey expected) {
        long seasonId = season.id();
        var next = rounds.next(seasonId);
        if (next.isEmpty()) {
            requireCompleted(seasonId);
            return new Progress(State.FINISHED, null, null);
        }

        var round = next.orElseThrow();
        validateRound(round, season);
        if (expected != null && !expected.equals(new RoundKey(round.competition(), round.number()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "L'échéance a changé. Consultez la progression.");
        }
        if (round.playerMatch() != null) {
            return new Progress(State.PLAYER_MATCH_READY, round.date(), round.playerMatch());
        }
        settleNeutralRound(ownerEmail, clubId, seasonId, round);
        return new Progress(State.NEUTRAL_ROUND_PLAYED, round.date(), null);
    }

    private void settleNeutralRound(String ownerEmail, long clubId, long seasonId, SportingRoundRepository.Round round) {
        switch (round.code()) {
            case "NATIONAL_CUP" -> cup.playRound(ownerEmail, round.competition(), round.number());
            case ChampionsLeagueCalendarRepository.CODE, ChampionsLeagueCalendarRepository.EUROPA ->
                    european.playNeutralRound(ownerEmail, clubId, seasonId, round.competition(), round.number());
            default -> throw new IllegalStateException("Une journée de championnat complète doit inclure le club utilisateur.");
        }
    }

    private void requireCompleted(long seasonId) {
        if (!calendar.isSeasonCompleted(seasonId)) {
            throw new IllegalStateException("La saison sportive est incomplète et aucun tour ne peut être réglé.");
        }
    }

    // Appelé sous le verrou du club dans les commandes rapide/direct.
    @Transactional(propagation = Propagation.MANDATORY)
    void requirePlayerMatch(long club, long seasonId, long matchId) {
        var season = calendar.findLatestSeason(club).filter(latest -> latest.id() == seasonId && latest.format().full())
                .orElseThrow(CareerMatchSimulationService.MatchNotPlayableException::new);
        var round = rounds.next(seasonId).orElseThrow(CareerMatchSimulationService.MatchNotPlayableException::new);
        validateRound(round, season);
        if (!Long.valueOf(matchId).equals(round.playerMatch())) {
            throw new CareerMatchSimulationService.MatchNotPlayableException("Un tour sportif précédent reste à régler.");
        }
    }

    private static void validateRound(SportingRoundRepository.Round round, CareerCalendarRepository.SeasonIdentity season) {
        var startsOn = season.startsOn();
        if (round.date().isBefore(startsOn)
                || round.date().isAfter(LocalDate.of(startsOn.getYear() + 1, 5, 31))) {
            throw new IllegalStateException("Tour attendu hors des bornes de la saison sportive.");
        }
        if (!round.materialized() || !round.consistent() || round.fixtures() != expectedFixtures(round, season.format())) {
            throw new IllegalStateException("Tour sportif incomplet ou non matérialisé : "
                    + round.code() + " " + round.number() + " le " + round.date() + ".");
        }
    }

    private static int expectedFixtures(SportingRoundRepository.Round round, SportingSeasonFormat format) {
        return switch (round.code()) {
            case "PILOT_LEAGUE" -> format.teams() / 2;
            case "NATIONAL_CUP" -> NationalCupFormat.forTeams(format.teams()).matches(round.number());
            case ChampionsLeagueCalendarRepository.CODE, ChampionsLeagueCalendarRepository.EUROPA ->
                    ChampionsLeaguePlayService.expectedFixtures(round.number());
            default -> throw new IllegalStateException("Compétition sportive inconnue.");
        };
    }

    enum State { NEUTRAL_ROUND_READY, NEUTRAL_ROUND_PLAYED, PLAYER_MATCH_READY, FINISHED }

    record Progress(State state, LocalDate date, Long matchId) {
    }

    record Boundary(State state, LocalDate date, Long matchId, Long competitionId, Integer round) {
    }

    private record RoundKey(long competitionId, int round) {
    }
}
