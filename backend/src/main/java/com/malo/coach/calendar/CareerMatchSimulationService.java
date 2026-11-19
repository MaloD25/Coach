package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.malo.coach.club.ClubRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CareerMatchSimulationService {

    private static final int PILOT_FIXTURES_PER_ROUND = 4;

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final NationalCupRoundService cupRounds;

    public CareerMatchSimulationService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            NationalCupRoundService cupRounds) {
        this.clubs = clubs;
        this.calendar = calendar;
        this.cupRounds = cupRounds;
    }

    @Transactional
    public MatchResult playMatch(String ownerEmail, long matchId) {
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(MatchNotFoundException::new);

        var fixture = calendar.findPlayablePlayerFixture(club.getId(), matchId)
                .orElseThrow(MatchNotFoundException::new);

        if (fixture.homeGoals() != null) {
            return toResult(matchId, fixture);
        }

        var nextMatch = calendar.findFirstPlayerMatch(fixture.seasonId())
                .filter(next -> next.matchId() == matchId)
                .orElseThrow(MatchNotPlayableException::new);

        switch (fixture.competitionCode()) {
            case "PILOT_LEAGUE" -> playLeagueRound(fixture);
            case "NATIONAL_CUP" ->
                    cupRounds.playRound(ownerEmail, fixture.competitionId(), fixture.round());
            default -> throw new IllegalStateException("Compétition non prise en charge.");
        }

        advanceNeutralCupRounds(ownerEmail, fixture.seasonId(), nextMatch.scheduledOn());

        return calendar.findPlayablePlayerFixture(club.getId(), matchId)
                .filter(played -> played.homeGoals() != null && played.awayGoals() != null)
                .map(played -> toResult(matchId, played))
                .orElseThrow(() -> new IllegalStateException("Le résultat du match est introuvable."));
    }

    private void playLeagueRound(CareerCalendarRepository.PlayableFixture fixture) {
        List<Long> roundFixtureIds = calendar.findRoundFixtureIds(
                fixture.seasonId(), fixture.competitionId(), fixture.round());

        if (roundFixtureIds.size() != PILOT_FIXTURES_PER_ROUND) {
            throw new IllegalStateException("La journée pilote est incomplète.");
        }

        for (long fixtureId : roundFixtureIds) {
            if (calendar.saveFixtureScore(fixtureId, rollGoals(), rollGoals()) != 1) {
                throw new IllegalStateException(
                        "Impossible d'enregistrer tous les scores de la journée.");
            }
        }
    }

    private MatchResult toResult(long matchId, CareerCalendarRepository.PlayableFixture fixture) {
        return new MatchResult(
                matchId, fixture.round(), fixture.homeGoals(), fixture.awayGoals(),
                fixture.homePenalties(), fixture.awayPenalties());
    }

    private void advanceNeutralCupRounds(String ownerEmail, long seasonId, LocalDate playedOn) {
        var pending = calendar.findNextPendingNationalCupRound(seasonId);

        if (pending.isEmpty()) {
            return;
        }

        boolean playerCalendarFinished = calendar.findFirstPlayerMatch(seasonId).isEmpty();

        while (pending.isPresent()) {
            var round = pending.orElseThrow();

            if (round.playerParticipates()
                    || (!playerCalendarFinished && round.scheduledOn().isAfter(playedOn))) {
                return;
            }

            cupRounds.playRound(ownerEmail, round.competitionId(), round.round());
            pending = calendar.findNextPendingNationalCupRound(seasonId);
        }
    }

    private int rollGoals() {
        return ThreadLocalRandom.current().nextInt(4);
    }

    public record MatchResult(
            long matchId,
            int round,
            int homeGoals,
            int awayGoals,
            Integer homePenalties,
            Integer awayPenalties) {
    }

    public static class MatchNotFoundException extends RuntimeException {
        public MatchNotFoundException() {
            super("Match introuvable pour ce club.");
        }
    }

    public static class MatchNotPlayableException extends RuntimeException {
        public MatchNotPlayableException() {
            super("Seul le prochain match peut être joué.");
        }
    }
}