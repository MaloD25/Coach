package com.malo.coach.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.malo.coach.calendar.CareerOpponentMatchService.Comparison;
import com.malo.coach.calendar.CareerOpponentMatchService.Rating;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.ClubTeamStrengthService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NationalCupRoundService {

    private static final int FINAL_ROUND = 3;
    private static final int WEEKS_BETWEEN_ROUNDS = 4;

    private final ClubRepository clubs;
    private final CareerCalendarRepository calendar;
    private final CareerMatchPerformanceService performances;
    private final CareerOpponentMatchService opponents;
    private final ClubTeamStrengthService teamStrength;
    private final MatchScoreSimulator simulator;
    private final NationalCupMatchResolver resolver = new NationalCupMatchResolver();

    public NationalCupRoundService(
            ClubRepository clubs,
            CareerCalendarRepository calendar, CareerMatchPerformanceService performances,
            CareerOpponentMatchService opponents, ClubTeamStrengthService teamStrength, MatchScoreSimulator simulator) {
        this.clubs = clubs;
        this.calendar = calendar;
        this.performances = performances;
        this.opponents = opponents;
        this.teamStrength = teamStrength;
        this.simulator = simulator;
    }

    @Transactional
    public void playRound(String ownerEmail, long competitionId, int round) {
        playRound(ownerEmail, competitionId, round, null);
    }

    @Transactional
    Comparison playRound(String ownerEmail, long competitionId, int round, CareerFixtureScore liveScore) {
        int expectedFixtures = switch (round) {
            case 1 -> 4;
            case 2 -> 2;
            case 3 -> 1;
            default -> throw new IllegalArgumentException("Tour de coupe inconnu.");
        };

        // On réutilise le verrou du club pris par la simulation de ligue.
        var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("Club introuvable."));

        long seasonId = calendar.findNationalCupSeasonId(club.getId(), competitionId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Coupe nationale introuvable pour ce club."));

        var fixtures = calendar.findNationalCupRound(seasonId, competitionId, round);

        if (fixtures.size() != expectedFixtures) {
            throw new IllegalStateException("Les affiches de ce tour ne sont pas complètes.");
        }

        if (liveScore != null && fixtures.stream().noneMatch(fixture -> fixture.id() == liveScore.fixtureId())) {
            throw new IllegalStateException("Le match du direct ne fait pas partie de ce tour.");
        }

        if (fixtures.stream().allMatch(fixture -> fixture.homeGoals() != null)) {
            return null;
        }

        if (fixtures.stream().anyMatch(fixture -> fixture.homeGoals() != null)) {
            throw new IllegalStateException("Ce tour est déjà partiellement joué.");
        }

        LocalDate roundDate = fixtures.getFirst().scheduledOn();

        if (fixtures.stream().anyMatch(fixture -> !roundDate.equals(fixture.scheduledOn()))) {
            throw new IllegalStateException("Les matchs d'un tour doivent partager la même date.");
        }

        var random = ThreadLocalRandom.current();
        var realTeamIds = new HashSet<Long>();
        for (var fixture : fixtures) {
            if (liveScore != null && fixture.id() == liveScore.fixtureId()) continue;
            if (fixture.homeRealOpponent()) realTeamIds.add(fixture.homeTeamId());
            if (fixture.awayRealOpponent()) realTeamIds.add(fixture.awayTeamId());
        }
        var realLineups = opponents.load(club.getId(), realTeamIds);
        Comparison comparison = null;
        List<Long> winners = new ArrayList<>(expectedFixtures);

        for (var fixture : fixtures) {
            boolean isLiveFixture = liveScore != null && fixture.id() == liveScore.fixtureId();
            int homeGoals;
            int awayGoals;
            if (isLiveFixture) {
                homeGoals = liveScore.homeGoals();
                awayGoals = liveScore.awayGoals();
            } else if (fixture.homeRealOpponent() || fixture.awayRealOpponent()) {
                Rating home = fixture.homePlayerControlled() ? Rating.of(teamStrength.calculateForClub(ownerEmail))
                        : CareerOpponentMatchService.rating(realLineups, fixture.homeTeamId(), fixture.homeTeam());
                Rating away = fixture.awayPlayerControlled() ? Rating.of(teamStrength.calculateForClub(ownerEmail))
                        : CareerOpponentMatchService.rating(realLineups, fixture.awayTeamId(), fixture.awayTeam());
                var score = simulator.simulate(home.effective(), away.effective(), random);
                homeGoals = score.homeGoals();
                awayGoals = score.awayGoals();
                if (fixture.homePlayerControlled()) {
                    comparison = new Comparison(home.original(), away.original());
                } else if (fixture.awayPlayerControlled()) {
                    comparison = new Comparison(away.original(), home.original());
                }
            } else {
                homeGoals = random.nextInt(4);
                awayGoals = random.nextInt(4);
            }
            var result = resolver.resolve(homeGoals, awayGoals, random);

            if (calendar.saveNationalCupScore(fixture.id(), result) != 1) {
                throw new IllegalStateException("Impossible d'enregistrer le résultat de coupe.");
            }

            long winnerId = result.winner() == NationalCupMatchResolver.Side.HOME
                    ? fixture.homeTeamId()
                    : fixture.awayTeamId();

            winners.add(winnerId);
        }

        var quickFixtures = fixtures.stream().map(CareerCalendarRepository.CupFixture::id)
                .filter(id -> liveScore == null || id != liveScore.fixtureId()).toList();
        performances.recordQuickRound(ownerEmail, quickFixtures, false, realLineups);

        if (round < FINAL_ROUND) {
            LocalDate nextDate = findNextRoundDate(seasonId, roundDate);

            for (int index = 0; index < winners.size(); index += 2) {
                calendar.insertNationalCupFixture(
                        seasonId, competitionId, round + 1, index / 2 + 1,
                        nextDate, winners.get(index), winners.get(index + 1));
            }
        }
        return comparison;
    }

    private LocalDate findNextRoundDate(long seasonId, LocalDate roundDate) {
        LocalDate candidate = roundDate.plusWeeks(WEEKS_BETWEEN_ROUNDS)
                .with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));

        while (calendar.hasFixtureOnDate(seasonId, candidate)) {
            candidate = candidate.plusWeeks(1);
        }

        return candidate;
    }
}
