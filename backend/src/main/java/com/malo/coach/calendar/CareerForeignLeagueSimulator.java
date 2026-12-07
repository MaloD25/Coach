package com.malo.coach.calendar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

import com.malo.coach.calendar.CareerForeignLeagueRepository.Result;
import com.malo.coach.calendar.CareerForeignLeagueRepository.Season;
import com.malo.coach.calendar.CareerForeignLeagueRepository.Side;
import com.malo.coach.calendar.CareerMatchPerformanceRepository.Performance;
import com.malo.coach.calendar.CareerOpponentLineupService.Lineup;
import com.malo.coach.calendar.ForeignLeagueTable.Standing;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CareerForeignLeagueSimulator {
    private final CareerForeignLeagueRepository editions;
    private final ChampionsLeagueRankings rankings;
    private final CareerOpponentRosterService rosters;
    private final CareerOpponentLineupService lineups;
    private final MatchScoreSimulator scores;
    private final SimulatedGoalAllocator goals = new SimulatedGoalAllocator();

    CareerForeignLeagueSimulator(CareerForeignLeagueRepository editions, ChampionsLeagueRankings rankings,
            CareerOpponentRosterService rosters, CareerOpponentLineupService lineups, MatchScoreSimulator scores) {
        this.editions = editions;
        this.rankings = rankings;
        this.rosters = rosters;
        this.lineups = lineups;
        this.scores = scores;
    }

    @Transactional(readOnly = true)
    public List<Long> foreignDivisions(long club, long season) {
        return foreignDivisions(editions.season(club, season, false));
    }

    @Transactional
    public List<Standing> simulate(long club, long season, long league, long seed) {
        var context = editions.season(club, season, true);
        if (editions.exists(club, season, league)) {
            return findStandings(club, season, league);
        }
        if (!foreignDivisions(context).contains(league)) {
            throw new IllegalArgumentException("La division demandée ne fait pas partie des quatre championnats étrangers.");
        }

        var participants = rankings.eligibleClubIds(club, league);
        if (participants.size() < 2) {
            throw new IllegalStateException("Effectif de clubs éligibles insuffisant pour la division " + league + ".");
        }
        var assignedTeams = rosters.createTeams(season, participants);
        var squads = rosters.findPlayersByTeamIds(club, assignedTeams);
        var prepared = new HashMap<Long, Team>();
        for (int index = 0; index < participants.size(); index++) {
            long realClub = participants.get(index);
            long team = assignedTeams.get(index);
            try {
                prepared.put(realClub, Team.from(team, lineups.select(squads.getOrDefault(team, List.of()))));
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Snapshot inutilisable pour le club " + realClub
                        + " dans la division " + league + ".", ex);
            }
        }
        long editionSeed = new SplittableRandom(seed ^ club).nextLong()
                ^ Long.rotateLeft(season, 21) ^ Long.rotateLeft(league, 42);
        editions.insert(club, season, league, play(context.start(), participants, prepared, editionSeed));
        return findStandings(club, season, league);
    }

    @Transactional(readOnly = true)
    public Map<Long, List<Long>> officialRankings(long club, long season, long domestic, Set<Long> divisions) {
        var persisted = editions.findDivisions(club, season);
        // Une saison clôturée avant l'introduction des éditions étrangères conserve le parcours historique.
        if (persisted.isEmpty()) {
            return Map.of();
        }
        var expected = new HashSet<>(divisions);
        expected.remove(domestic);
        if (!expected.equals(Set.copyOf(persisted)) || expected.size() != 4) {
            throw new IllegalStateException("Les quatre éditions étrangères officielles de la saison sont requises.");
        }
        var rankings = new HashMap<Long, List<Long>>();
        for (long division : persisted) {
            rankings.put(division, findStandings(club, season, division).stream().map(Standing::clubId).toList());
        }
        return Map.copyOf(rankings);
    }

    @Transactional(readOnly = true)
    public List<Standing> findStandings(long club, long season, long league) {
        var standings = findCompleteScoreStandings(club, season, league);
        if (standings.isEmpty() || !editions.hasCompletePerformances(club, season, league)) {
            throw incomplete(league);
        }
        return standings;
    }

    List<Standing> findCompleteScoreStandings(long club, long season, long league) {
        var participants = editions.findParticipants(club, season, league);
        var results = editions.findResults(club, season, league);
        var table = new ForeignLeagueTable(List.copyOf(participants.values()));
        var pairs = new HashSet<Pair>();
        for (var match : results) {
            var home = participants.get(match.home());
            var away = participants.get(match.away());
            if (home == null || away == null || home.equals(away)
                    || !match.complete() || !"FOREIGN".equals(match.source())
                    || !pairs.add(new Pair(match.home(), match.away()))) {
                return List.of();
            }
            table.record(home.id(), away.id(), match.homeGoals(), match.awayGoals());
        }
        if (participants.size() < 2 || pairs.size() != participants.size() * (participants.size() - 1)) {
            return List.of();
        }
        return table.standings();
    }

    private IllegalStateException incomplete(long league) {
        return new IllegalStateException("Résultats officiels absents, incomplets ou incohérents pour la division " + league + ".");
    }

    private List<Long> foreignDivisions(Season season) {
        var divisions = rankings.firstDivisions();
        var domestic = divisions.entrySet().stream()
                .filter(entry -> CareerSeasonService.catalogCountries(entry.getKey()).contains(
                        season.country().strip().toLowerCase(java.util.Locale.ROOT)))
                .map(Map.Entry::getValue).findFirst().orElse(null);
        if (divisions.size() != 5 || domestic == null || season.league() != null && !season.league().equals(domestic)) {
            throw new IllegalStateException("Les cinq premières divisions du catalogue et le championnat national sont requis.");
        }
        return divisions.values().stream().filter(league -> !league.equals(domestic)).sorted().toList();
    }

    List<Result> play(LocalDate start, List<Long> participants, Map<Long, Team> teams, long seed) {
        var fixtures = new LeagueScheduleGenerator().generateWithByes(participants);
        var results = new ArrayList<Result>(fixtures.size());
        for (var fixture : fixtures) {
            var home = teams.get(fixture.homeTeamId());
            var away = teams.get(fixture.awayTeamId());
            // Stable club identities, independent of fixture and season team insertion order.
            long matchSeed = new SplittableRandom(seed ^ fixture.homeTeamId()).nextLong()
                    ^ Long.rotateLeft(fixture.awayTeamId(), 32);
            var random = new SplittableRandom(matchSeed);
            var score = scores.simulate(home.strength(), away.strength(), random.split());
            results.add(new Result(fixture.round(), start.plusDays(fixture.round() - 1L),
                    side(home, score.homeGoals(), random.split()), side(away, score.awayGoals(), random.split())));
        }
        return List.copyOf(results);
    }

    private Side side(Team team, int score, SplittableRandom random) {
        var allocated = goals.allocate(team.candidates(), score, random);
        return new Side(team.id(), score, team.players().stream().map(player -> new Performance(
                player.number(), player.name(), player.position(), 90, allocated.getOrDefault(player.number(), 0), null))
                .toList());
    }

    record Team(long id, double strength, List<Performance> players, List<SimulatedGoalAllocator.Candidate> candidates) {
        static Team from(long id, Lineup lineup) {
            var players = lineup.starters().stream().map(starter -> new Performance(starter.player().snapshotPlayerId(),
                    starter.player().name(), starter.assignedPosition(), 90, 0, null)).toList();
            var candidates = lineup.starters().stream().map(starter -> new SimulatedGoalAllocator.Candidate(
                    starter.player().snapshotPlayerId(), starter.assignedPosition(), starter.player().overallRating())).toList();
            return new Team(id, lineup.effectiveStrength(), players, candidates);
        }
    }

    private record Pair(long home, long away) {
    }
}
