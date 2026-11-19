package com.malo.coach.calendar;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.malo.coach.club.ClubRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;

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
        // Le second appel attend la fin de la transaction du premier.
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(MatchNotFoundException::new);

        var fixture = calendar.findPilotPlayerFixture(club.getId(), matchId)
                .orElseThrow(MatchNotFoundException::new);

        // Vérifier d'abord si le match est joué rend la répétition sans effet.
        if (fixture.homeGoals() != null) {
            return new MatchResult(
                    matchId, fixture.round(), fixture.homeGoals(), fixture.awayGoals());
        }

        var nextMatch = calendar.findFirstPlayerMatch(fixture.seasonId())
                .filter(next -> next.matchId() == matchId)
                .orElseThrow(MatchNotPlayableException::new);

        List<Long> roundFixtureIds = calendar.findRoundFixtureIds(
                fixture.seasonId(), fixture.competitionId(), fixture.round());

        if (roundFixtureIds.size() != PILOT_FIXTURES_PER_ROUND) {
            throw new IllegalStateException("La journée pilote est incomplète.");
        }

        int playerMatchHomeGoals = rollGoals();
        int playerMatchAwayGoals = rollGoals();

        for (long fixtureId : roundFixtureIds) {
            int homeGoals = fixtureId == matchId ? playerMatchHomeGoals : rollGoals();
            int awayGoals = fixtureId == matchId ? playerMatchAwayGoals : rollGoals();

            if (calendar.saveFixtureScore(fixtureId, homeGoals, awayGoals) != 1) {
                throw new IllegalStateException(
                        "Impossible d'enregistrer tous les scores de la journée.");
            }
        }

        advanceNeutralCupRounds(ownerEmail, fixture.seasonId(), nextMatch.scheduledOn());

        return new MatchResult(
                matchId, fixture.round(), playerMatchHomeGoals, playerMatchAwayGoals);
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

    public record MatchResult(long matchId, int round, int homeGoals, int awayGoals) {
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