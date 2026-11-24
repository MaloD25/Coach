package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.malo.coach.club.ClubRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.malo.coach.club.ClubLineupService;

@Service
public class CareerMatchSimulationService {

    private static final int PILOT_FIXTURES_PER_ROUND = 4;

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final NationalCupRoundService cupRounds;
    private final ClubLineupService lineups;
    private final CareerPlayerMatchStatsRepository playerStats;

    private final SimulatedGoalAllocator goalAllocator = new SimulatedGoalAllocator();

    public CareerMatchSimulationService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            NationalCupRoundService cupRounds,
            ClubLineupService lineups,
            CareerPlayerMatchStatsRepository playerStats) {

        this.clubs = clubs;
        this.calendar = calendar;
        this.cupRounds = cupRounds;
        this.lineups = lineups;
        this.playerStats = playerStats;
    }

    @Transactional
    public MatchResult playMatch(String ownerEmail, long matchId) {
        return settleMatch(ownerEmail, matchId, null);
    }

    @Transactional
    public MatchResult saveLiveResult(
            String ownerEmail, long matchId, int homeGoals, int awayGoals) {
        return settleMatch(ownerEmail, matchId, new CareerFixtureScore(matchId, homeGoals, awayGoals));
    }

    private MatchResult settleMatch(String ownerEmail, long matchId, CareerFixtureScore liveScore) {
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(MatchNotFoundException::new);

        var fixture = calendar.findPlayablePlayerFixture(club.getId(), matchId)
                .orElseThrow(MatchNotFoundException::new);

        if (fixture.homeGoals() != null) {
            if (liveScore != null && (fixture.homeGoals() != liveScore.homeGoals()
                    || fixture.awayGoals() != liveScore.awayGoals())) {
                throw new MatchNotPlayableException(
                        "Le match est déjà enregistré avec un autre score.");
            }

            return toResult(matchId, fixture);
        }

        var nextMatch = calendar.findFirstPlayerMatch(fixture.seasonId())
                .filter(next -> next.matchId() == matchId)
                .orElseThrow(MatchNotPlayableException::new);

        switch (fixture.competitionCode()) {
            case "PILOT_LEAGUE" -> playLeagueRound(fixture, liveScore);
            case "NATIONAL_CUP" -> {
                if (liveScore == null) {
                    cupRounds.playRound(ownerEmail, fixture.competitionId(), fixture.round());
                } else {
                    cupRounds.playRound(ownerEmail, fixture.competitionId(), fixture.round(), liveScore);
                }
            }
            default -> throw new IllegalStateException("Compétition non prise en charge.");
        }

        advanceNeutralCupRounds(ownerEmail, fixture.seasonId(), nextMatch.scheduledOn());

        var result = calendar.findPlayablePlayerFixture(
                club.getId(), matchId)
                .filter(played -> played.homeGoals() != null
                        && played.awayGoals() != null)
                .map(played -> toResult(matchId, played))
                .orElseThrow(() -> new IllegalStateException(
                        "Le résultat du match est introuvable."));

        if (liveScore == null) {

            int ownGoals = nextMatch.playerAtHome()
                    ? result.homeGoals()
                    : result.awayGoals();

            saveSimulatedPlayerGoals(
                    ownerEmail,
                    club.getId(),
                    matchId,
                    ownGoals);
        }

        return result;

    }

    private void playLeagueRound(
            CareerCalendarRepository.PlayableFixture fixture, CareerFixtureScore liveScore) {
        List<Long> roundFixtureIds = calendar.findRoundFixtureIds(
                fixture.seasonId(), fixture.competitionId(), fixture.round());

        if (roundFixtureIds.size() != PILOT_FIXTURES_PER_ROUND) {
            throw new IllegalStateException("La journée pilote est incomplète.");
        }

        if (liveScore != null && !roundFixtureIds.contains(liveScore.fixtureId())) {
            throw new IllegalStateException("Le match du direct ne fait pas partie de cette journée.");
        }

        for (long fixtureId : roundFixtureIds) {
            boolean isLiveFixture = liveScore != null && fixtureId == liveScore.fixtureId();
            int homeGoals = isLiveFixture ? liveScore.homeGoals() : rollGoals();
            int awayGoals = isLiveFixture ? liveScore.awayGoals() : rollGoals();

            if (calendar.saveFixtureScore(fixtureId, homeGoals, awayGoals) != 1) {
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

    private void saveSimulatedPlayerGoals(
            String ownerEmail,
            long clubId,
            long matchId,
            int goals) {

        if (goals < 0) {
            throw new IllegalArgumentException(
                    "Le nombre de buts ne peut pas être négatif.");
        }

        if (goals == 0) {
            return;
        }

        // Compatibilité avec les anciennes simulations de test
        // qui utilisent des clubs sans aucun joueur.
        if (clubs.findSquadPlayerIds(clubId).isEmpty()) {
            return;
        }

        // Récupère ou initialise le onze enregistré.
        lineups.getOrInitializeMyLineup(ownerEmail);

        var starters = playerStats.findClubStartingPlayers(clubId);

        if (starters.size() != 11) {
            throw new IllegalStateException(
                    "La composition doit contenir 11 titulaires.");
        }

        var allocated = goalAllocator.allocate(
                starters,
                goals,
                ThreadLocalRandom.current());

        for (var entry : allocated.entrySet()) {
            playerStats.saveGoals(
                    matchId,
                    entry.getKey(),
                    entry.getValue());
        }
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
            this("Seul le prochain match peut être joué.");
        }

        public MatchNotPlayableException(String message) {
            super(message);
        }
    }
}