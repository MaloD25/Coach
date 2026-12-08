package com.malo.coach.calendar;

import java.time.LocalDate;

import com.malo.coach.club.ClubRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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
        var next = rounds.next(seasonId);
        if (next.isEmpty()) {
            if (!calendar.isSeasonCompleted(seasonId)) {
                throw new IllegalStateException("La saison sportive est incomplète et aucun tour ne peut être réglé.");
            }
            return new Progress(State.FINISHED, null, null);
        }

        var round = next.orElseThrow();
        validateRound(round, season);
        if (round.playerMatch() != null) {
            return new Progress(State.PLAYER_MATCH_READY, round.date(), round.playerMatch());
        }
        switch (round.code()) {
            case "NATIONAL_CUP" -> cup.playRound(ownerEmail, round.competition(), round.number());
            case ChampionsLeagueCalendarRepository.CODE, ChampionsLeagueCalendarRepository.EUROPA ->
                    european.playNeutralRound(ownerEmail, club.getId(), seasonId, round.competition(), round.number());
            default -> throw new IllegalStateException("Une journée de championnat complète doit inclure le club utilisateur.");
        }
        return new Progress(State.NEUTRAL_ROUND_PLAYED, round.date(), null);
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

    enum State { NEUTRAL_ROUND_PLAYED, PLAYER_MATCH_READY, FINISHED }

    record Progress(State state, LocalDate date, Long matchId) {
    }
}
