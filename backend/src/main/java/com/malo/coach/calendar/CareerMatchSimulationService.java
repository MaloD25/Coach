package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.ClubTeamStrengthService;
import com.malo.coach.news.ClubNewsService;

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
    private final ClubTeamStrengthService teamStrength;

    private final MatchScoreSimulator scoreSimulator = new MatchScoreSimulator();
    private final ClubNewsService news;

    public CareerMatchSimulationService(
            ClubRepository clubs,
            CareerCalendarRepository calendar,
            NationalCupRoundService cupRounds,
            ClubLineupService lineups,
            CareerPlayerMatchStatsRepository playerStats,
            ClubTeamStrengthService teamStrength,
            ClubNewsService news) {

        this.clubs = clubs;
        this.calendar = calendar;
        this.cupRounds = cupRounds;
        this.lineups = lineups;
        this.playerStats = playerStats;
        this.teamStrength = teamStrength;
        this.news = news;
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

        boolean upset = false;
        switch (fixture.competitionCode()) {
            case "PILOT_LEAGUE" ->
                upset = playLeagueRound(ownerEmail, fixture, liveScore);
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

            // Publier le résultat après
            // l'enregistrement des buteurs.

            news.publishMatchResult(
                    ownerEmail,
                    fixture.seasonId(),
                    matchId,
                    upset ? List.of("Le club remporte le match face à une équipe mieux notée.")
                            : List.of());
        }

        return result;

    }

    private boolean playLeagueRound(
            String ownerEmail,
            CareerCalendarRepository.PlayableFixture fixture,
            CareerFixtureScore liveScore) {

        // Récupérer les quatre rencontres de la journée.
        var matches = calendar.findRoundMatches(
                fixture.seasonId(),
                fixture.competitionId(),
                fixture.round());

        if (matches.size() != PILOT_FIXTURES_PER_ROUND) {
            throw new IllegalStateException(
                    "La journée pilote est incomplète.");
        }

        // Une journée doit contenir exactement un match
        // impliquant le club du joueur.
        long playerMatches = matches.stream()
                .filter(match -> match.homePlayerControlled()
                        || match.awayPlayerControlled())
                .count();

        if (playerMatches != 1) {
            throw new IllegalStateException(
                    "La journée doit contenir un match du joueur.");
        }

        // En direct, vérifier que le score transmis correspond
        // bien à la rencontre du joueur.
        if (liveScore != null && matches.stream()
                .noneMatch(match -> match.fixtureId() == liveScore.fixtureId()
                        && (match.homePlayerControlled()
                                || match.awayPlayerControlled()))) {

            throw new IllegalStateException(
                    "Le score du direct ne correspond pas au match du joueur.");
        }

        // Pour un match rapide, calculer la puissance
        // à partir de la véritable composition enregistrée.
        // En direct, le score du joueur est déjà connu.
        double ownStrength = liveScore == null
                ? teamStrength.calculateForClub(ownerEmail)
                        .averageRating()
                : Double.NaN;

        boolean upset = false;
        for (var match : matches) {

            boolean isLiveFixture = liveScore != null
                    && match.fixtureId() == liveScore.fixtureId();

            int homeGoals;
            int awayGoals;

            if (isLiveFixture) {

                // Ne jamais recalculer un score joué en direct.
                homeGoals = liveScore.homeGoals();
                awayGoals = liveScore.awayGoals();

            } else {

                // Déterminer la puissance des deux équipes.
                double homeStrength = match.homePlayerControlled()
                        ? ownStrength
                        : PilotOpponentCatalog.ratingFor(
                                match.homeTeam());

                double awayStrength = match.awayPlayerControlled()
                        ? ownStrength
                        : PilotOpponentCatalog.ratingFor(
                                match.awayTeam());

                // Simuler le résultat selon les puissances.
                var score = scoreSimulator.simulate(
                        homeStrength,
                        awayStrength,
                        ThreadLocalRandom.current());

                homeGoals = score.homeGoals();
                awayGoals = score.awayGoals();
                if (match.homePlayerControlled()) {
                    upset = homeGoals > awayGoals && awayStrength - homeStrength >= 5;
                } else if (match.awayPlayerControlled()) {
                    upset = awayGoals > homeGoals && homeStrength - awayStrength >= 5;
                }
            }

            // Enregistrer chaque résultat en base.
            if (calendar.saveFixtureScore(
                    match.fixtureId(),
                    homeGoals,
                    awayGoals) != 1) {

                throw new IllegalStateException(
                        "Impossible d'enregistrer tous les scores de la journée.");
            }
        }
        return upset;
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