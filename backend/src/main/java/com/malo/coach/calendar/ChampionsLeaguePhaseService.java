package com.malo.coach.calendar;

import com.malo.coach.calendar.CareerOpponentRosterService.SnapshotPlayer;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

@Service
class ChampionsLeaguePhaseService {
    private static final int TEAM_COUNT = 24;
    private static final int MATCH_COUNT = 72;
    private static final int QUALIFIED_COUNT = 16;

    private final CareerOpponentLineupService lineups;
    private final MatchScoreSimulator simulator;

    ChampionsLeaguePhaseService(CareerOpponentLineupService lineups, MatchScoreSimulator simulator) {
        this.lineups = lineups;
        this.simulator = simulator;
    }

    /**
     * Simule les rencontres adverses sans résultat officiel parmi les affiches demandées.
     * Le service appelant décide quand officialiser les scores retournés.
     */
    List<CareerFixtureScore> simulateOpponents(List<Fixture> fixtures, List<CareerFixtureScore> officialScores,
                                               Map<Long, List<SnapshotPlayer>> snapshots, RandomGenerator random) {
        var matches = indexFixtures(fixtures);
        var official = indexScores(officialScores, matches);
        Map<Long, Double> strengths = new HashMap<>();
        List<CareerFixtureScore> simulated = new ArrayList<>();
        for (var fixture : fixtures.stream().sorted(Comparator.comparingLong(Fixture::id)).toList()) {
            if (fixture.home().playerControlled() || fixture.away().playerControlled()
                    || official.containsKey(fixture.id())) {
                continue;
            }
            double home = strengths.computeIfAbsent(fixture.home().id(), id -> effectiveStrength(id, snapshots));
            double away = strengths.computeIfAbsent(fixture.away().id(), id -> effectiveStrength(id, snapshots));
            var score = simulator.simulate(home, away, random);
            simulated.add(new CareerFixtureScore(fixture.id(), score.homeGoals(), score.awayGoals()));
        }
        return List.copyOf(simulated);
    }

    Table standings(List<Team> participants, List<Fixture> fixtures, List<CareerFixtureScore> officialScores) {
        var matches = indexFixtures(fixtures);
        var official = indexScores(officialScores, matches);
        Map<Long, Totals> totals = new HashMap<>();
        for (var team : participants) {
            if (totals.putIfAbsent(team.id(), new Totals(team)) != null) {
                throw new IllegalArgumentException("Un participant de la phase de ligue est en double.");
            }
        }
        if (totals.size() != TEAM_COUNT || matches.size() != MATCH_COUNT) {
            throw new IllegalArgumentException("La phase de ligue exige 24 équipes et 72 rencontres.");
        }

        for (var fixture : fixtures) {
            var home = totals.get(fixture.home().id());
            var away = totals.get(fixture.away().id());
            if (home == null || away == null || !home.team.equals(fixture.home()) || !away.team.equals(fixture.away())) {
                throw new IllegalArgumentException("Une rencontre contient une équipe étrangère à ce tirage.");
            }
            home.scheduledHome++;
            away.scheduledAway++;
            var score = official.get(fixture.id());
            if (score != null) {
                home.record(score.homeGoals(), score.awayGoals());
                away.record(score.awayGoals(), score.homeGoals());
            }
        }
        if (totals.values().stream().anyMatch(row -> row.scheduledHome != 3 || row.scheduledAway != 3)) {
            throw new IllegalArgumentException("Chaque équipe doit jouer trois fois à domicile et trois à l'extérieur.");
        }

        var sorted = totals.values().stream().sorted(
                Comparator.comparingInt(Totals::points).reversed()
                        .thenComparing(Comparator.comparingInt(Totals::goalDifference).reversed())
                        .thenComparing(Comparator.comparingInt((Totals row) -> row.goalsFor).reversed())
                        .thenComparing(row -> row.team.name())
                        .thenComparingLong(row -> row.team.id())).toList();
        List<CareerLeagueStanding> standings = new ArrayList<>(TEAM_COUNT);
        for (int index = 0; index < sorted.size(); index++) {
            standings.add(sorted.get(index).standing(index + 1));
        }
        return new Table(standings, official.size() == MATCH_COUNT);
    }

    private double effectiveStrength(long teamId, Map<Long, List<SnapshotPlayer>> snapshots) {
        var snapshot = snapshots.get(teamId);
        if (snapshot == null) {
            throw new IllegalArgumentException("Effectif sauvegardé introuvable pour l'équipe " + teamId + ".");
        }
        return lineups.select(snapshot).effectiveStrength();
    }

    private static Map<Long, Fixture> indexFixtures(List<Fixture> fixtures) {
        Map<Long, Fixture> indexed = new HashMap<>();
        Set<ClubPair> opponents = new HashSet<>();
        for (var fixture : fixtures) {
            long homeId = fixture.home().id();
            long awayId = fixture.away().id();
            if (homeId == awayId || !opponents.add(new ClubPair(Math.min(homeId, awayId), Math.max(homeId, awayId)))
                    || indexed.putIfAbsent(fixture.id(), fixture) != null) {
                throw new IllegalArgumentException("Rencontre de phase de ligue invalide ou en double.");
            }
        }
        return indexed;
    }

    private static Map<Long, CareerFixtureScore> indexScores(List<CareerFixtureScore> scores, Map<Long, Fixture> fixtures) {
        Map<Long, CareerFixtureScore> indexed = new HashMap<>();
        for (var score : scores) {
            if (!fixtures.containsKey(score.fixtureId())) {
                throw new IllegalArgumentException("Le score officiel ne correspond à aucune rencontre demandée.");
            }
            var previous = indexed.putIfAbsent(score.fixtureId(), score);
            if (previous != null && !previous.equals(score)) {
                throw new IllegalArgumentException("Une rencontre a deux scores officiels contradictoires.");
            }
        }
        return indexed;
    }

    record Team(long id, String name, boolean playerControlled, Long clubLogoId) {
        Team {
            if (id <= 0 || name == null || name.isBlank()) {
                throw new IllegalArgumentException("Identité d'équipe invalide.");
            }
        }
    }

    record Fixture(long id, Team home, Team away) {
        Fixture {
            if (id <= 0) {
                throw new IllegalArgumentException("Identifiant de rencontre invalide.");
            }
        }
    }

    record Table(List<CareerLeagueStanding> standings, boolean complete) {
        Table {
            standings = List.copyOf(standings);
        }

        List<CareerLeagueStanding> qualified() {
            return complete ? standings.subList(0, QUALIFIED_COUNT) : List.of();
        }

        List<CareerLeagueStanding> eliminated() {
            return complete ? standings.subList(QUALIFIED_COUNT, TEAM_COUNT) : List.of();
        }
    }

    private record ClubPair(long firstId, long secondId) {
    }

    private static final class Totals {
        private final Team team;
        private int scheduledHome;
        private int scheduledAway;
        private int wins;
        private int draws;
        private int losses;
        private int goalsFor;
        private int goalsAgainst;

        private Totals(Team team) {
            this.team = team;
        }

        private void record(int scored, int conceded) {
            goalsFor += scored;
            goalsAgainst += conceded;
            if (scored > conceded) {
                wins++;
            } else if (scored == conceded) {
                draws++;
            } else {
                losses++;
            }
        }

        private int points() {
            return wins * 3 + draws;
        }

        private int goalDifference() {
            return goalsFor - goalsAgainst;
        }

        private CareerLeagueStanding standing(int position) {
            return new CareerLeagueStanding(position, team.id(), team.name(), team.playerControlled(),
                    wins + draws + losses, wins, draws, losses, goalsFor, goalsAgainst, goalDifference(),
                    points(), team.clubLogoId());
        }
    }
}
