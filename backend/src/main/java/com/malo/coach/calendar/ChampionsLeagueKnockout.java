package com.malo.coach.calendar;

import com.malo.coach.calendar.MatchScoreSimulator.Score;
import com.malo.coach.calendar.NationalCupMatchResolver.PenaltyScore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.random.RandomGenerator;

final class ChampionsLeagueKnockout {
    private static final List<Integer> ROUND_OF_16_SEEDS = List.of(1, 8, 4, 5, 2, 7, 3, 6);

    /**
     * Reconstruit le tableau depuis le classement et les résultats officiels, sans effet de bord.
     * Un résultat identique peut être relu, mais une seconde version du même match est refusée.
     */
    Bracket build(ChampionsLeaguePhaseService.Table table, List<OfficialResult> results) {
        if (!table.complete()) {
            throw new IllegalStateException("La phase de ligue doit être officiellement terminée.");
        }
        var seeds = table.qualified();
        validateParticipants(seeds);
        var ordered = new ArrayList<CareerLeagueStanding>();
        for (int seed : ROUND_OF_16_SEEDS) {
            ordered.add(seeds.get(seed - 1));
            ordered.add(seeds.get(16 - seed));
        }
        return progress(ordered, results, true);
    }

    static Draw draw(List<CareerLeagueStanding> participants, RandomGenerator random) {
        validateParticipants(participants);
        var ordered = new ArrayList<>(participants);
        Collections.shuffle(ordered, random);
        return new Draw(ordered);
    }

    Bracket build(Draw draw, List<OfficialResult> results) {
        return progress(draw.ordered(), results, false);
    }

    private static void validateParticipants(List<CareerLeagueStanding> participants) {
        if (participants.size() != 16
                || new HashSet<>(participants.stream().map(CareerLeagueStanding::teamId).toList()).size() != 16) {
            throw new IllegalArgumentException("Le tableau exige seize équipes qualifiées distinctes.");
        }
    }

    private Bracket progress(List<CareerLeagueStanding> ordered, List<OfficialResult> results, boolean seeded) {
        Map<MatchKey, OfficialResult> remaining = new HashMap<>();
        for (var result : results) {
            var previous = remaining.putIfAbsent(result.match().key(), result);
            if (previous != null && !previous.equals(result)) {
                throw new IllegalArgumentException("Deux résultats officiels diffèrent pour la même rencontre.");
            }
        }

        List<Tie> ties = new ArrayList<>();
        Map<Integer, CareerLeagueStanding> winners = Map.of();
        for (var round : Round.values()) {
            Map<Integer, CareerLeagueStanding> nextWinners = new HashMap<>();
            for (int slot = 1; slot <= round.slots; slot++) {
                CareerLeagueStanding first;
                CareerLeagueStanding second;
                if (round == Round.ROUND_OF_16) {
                    first = ordered.get(2 * slot - 2);
                    second = ordered.get(2 * slot - 1);
                } else {
                    first = winners.get(2 * slot - 1);
                    second = winners.get(2 * slot);
                    if (first == null || second == null) {
                        continue;
                    }
                }
                var tie = resolve(round, slot, first, second, remaining, seeded);
                ties.add(tie);
                tie.winner().ifPresent(winner -> nextWinners.put(tie.slot(), winner));
            }
            winners = nextWinners;
        }
        if (!remaining.isEmpty()) {
            throw new IllegalArgumentException("Un résultat concerne une rencontre qui n'est pas encore jouable.");
        }
        return new Bracket(ties, Optional.ofNullable(winners.get(1)));
    }

    private Tie resolve(Round round, int slot, CareerLeagueStanding first, CareerLeagueStanding second,
                        Map<MatchKey, OfficialResult> remaining, boolean seeded) {
        if (round == Round.FINAL) {
            var match = new Match(new MatchKey(round, slot, 1), first, second);
            var result = consume(match, remaining);
            var winner = result == null ? Optional.<CareerLeagueStanding>empty()
                    : Optional.of(decide(match, result, 0, 0).winner());
            return new Tie(round, slot, List.of(match), Optional.empty(), winner);
        }

        var firstLegHome = seeded && first.position() < second.position() ? second : first;
        var firstLegAway = firstLegHome.equals(first) ? second : first;
        var firstLeg = new Match(new MatchKey(round, slot, 1), firstLegHome, firstLegAway);
        var secondLeg = new Match(new MatchKey(round, slot, 2), firstLegAway, firstLegHome);
        var matches = List.of(firstLeg, secondLeg);
        var firstResult = consume(firstLeg, remaining);
        if (firstResult == null) {
            return new Tie(round, slot, matches, Optional.empty(), Optional.empty());
        }
        if (firstResult.extraTime() != null || firstResult.shootout() != null) {
            throw new IllegalArgumentException("Le match aller ne comporte pas de départage.");
        }
        int homeGoals = firstResult.regulation().awayGoals();
        int awayGoals = firstResult.regulation().homeGoals();
        var secondResult = consume(secondLeg, remaining);
        if (secondResult == null) {
            return new Tie(round, slot, matches, Optional.of(new Score(homeGoals, awayGoals)), Optional.empty());
        }
        var outcome = decide(secondLeg, secondResult, homeGoals, awayGoals);
        return new Tie(round, slot, matches, Optional.of(outcome.score()), Optional.of(outcome.winner()));
    }

    private static OfficialResult consume(Match match, Map<MatchKey, OfficialResult> remaining) {
        var result = remaining.remove(match.key());
        if (result != null && !result.match().equals(match)) {
            throw new IllegalArgumentException("Les équipes du résultat ne correspondent pas au tableau.");
        }
        return result;
    }

    private static Outcome decide(Match match, OfficialResult result, int homeBefore, int awayBefore) {
        int home = homeBefore + result.regulation().homeGoals();
        int away = awayBefore + result.regulation().awayGoals();
        if (home != away) {
            if (result.extraTime() != null || result.shootout() != null) {
                throw new IllegalArgumentException("Aucun départage n'est permis lorsque le score désigne un vainqueur.");
            }
            return new Outcome(new Score(home, away), home > away ? match.home() : match.away());
        }
        if (result.extraTime() == null) {
            throw new IllegalArgumentException("Le score des prolongations est obligatoire en cas d'égalité.");
        }
        home += result.extraTime().homeGoals();
        away += result.extraTime().awayGoals();
        var shootout = result.shootout();
        if (home != away) {
            if (shootout != null) {
                throw new IllegalArgumentException("Les prolongations ont déjà désigné un vainqueur.");
            }
            return new Outcome(new Score(home, away), home > away ? match.home() : match.away());
        }
        if (shootout == null || shootout.homeScored() < 0 || shootout.awayScored() < 0
                || shootout.homeScored() == shootout.awayScored()) {
            throw new IllegalArgumentException("Une séance de tirs au but décisive est obligatoire.");
        }
        return new Outcome(new Score(home, away), shootout.homeScored() > shootout.awayScored() ? match.home() : match.away());
    }

    private record Outcome(Score score, CareerLeagueStanding winner) {
    }

    enum Round {
        ROUND_OF_16(8), QUARTER_FINAL(4), SEMI_FINAL(2), FINAL(1);

        private final int slots;

        Round(int slots) {
            this.slots = slots;
        }
        int slots() {
            return slots;
        }
    }

    record MatchKey(Round round, int slot, int leg) {
    }

    /** L'ordre du tirage fixe les paires et l'équipe qui reçoit à l'aller. */
    record Draw(List<CareerLeagueStanding> ordered) {
        Draw {
            validateParticipants(ordered);
            ordered = List.copyOf(ordered);
        }
    }

    record Match(MatchKey key, CareerLeagueStanding home, CareerLeagueStanding away) {
        boolean neutralVenue() {
            return key.round() == Round.FINAL;
        }

        boolean playerControlled() {
            return home.playerControlled() || away.playerControlled();
        }
    }

    record OfficialResult(Match match, Score regulation, Score extraTime, PenaltyScore shootout) {
        OfficialResult {
            Objects.requireNonNull(match);
            Objects.requireNonNull(regulation);
        }
    }

    /** Le score cumulé est présenté dans le sens domicile/extérieur du retour. */
    record Tie(Round round, int slot, List<Match> matches, Optional<Score> aggregate, Optional<CareerLeagueStanding> winner) {
        Optional<Match> nextMatch() {
            if (winner.isPresent()) {
                return Optional.empty();
            }
            return Optional.of(aggregate.isPresent() ? matches.get(1) : matches.getFirst());
        }
    }

    record Bracket(List<Tie> ties, Optional<CareerLeagueStanding> champion) {
        Bracket {
            ties = List.copyOf(ties);
        }
    }
}
