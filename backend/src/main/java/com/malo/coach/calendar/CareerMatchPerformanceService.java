package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import com.malo.coach.calendar.CareerOpponentLineupService.Lineup;
import com.malo.coach.calendar.CareerMatchPerformanceRepository.Match;
import com.malo.coach.calendar.CareerMatchPerformanceRepository.Performance;
import com.malo.coach.calendar.CareerMatchPerformanceRepository.Team;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.club.ClubLineupService;
import com.malo.coach.club.ClubService;
import com.malo.coach.club.SquadPlayerResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
class CareerMatchPerformanceService {

    private final CareerMatchPerformanceRepository store;
    private final CareerPlayerMatchStatsRepository legacy;
    private final ClubService clubs;
    private final ClubLineupService lineups;
    private final CareerCompetitionJournal journal;
    private final SimulatedGoalAllocator goals = new SimulatedGoalAllocator();

    CareerMatchPerformanceService(CareerMatchPerformanceRepository store,
            CareerPlayerMatchStatsRepository legacy, ClubService clubs, ClubLineupService lineups,
            CareerCompetitionJournal journal) {
        this.store = store;
        this.legacy = legacy;
        this.clubs = clubs;
        this.lineups = lineups;
        this.journal = journal;
    }

    public void recordQuickRound(String email, List<Long> fixtures, boolean closesLeagueRound,
            Map<Long, Lineup> realLineups) {
        var matches = store.findMatches(fixtures);
        for (var match : matches) {
            var home = simulate(email, match, match.home(), realLineups.get(match.home().id()));
            var away = simulate(email, match, match.away(), realLineups.get(match.away().id()));
            if (!home.isEmpty() || !away.isEmpty()) {
                record(match, "QUICK", home, away);
            }
            journal.afterFixture(match, home, away);
        }
        if (closesLeagueRound && !matches.isEmpty()) {
            journal.afterLeagueRound(matches.getLast());
        }
    }

    public void recordLive(long fixtureId, LiveMatchSessionService.Kickoff kickoff, LiveMatchEngine.State state) {
        var match = store.findMatch(fixtureId);
        var home = fromEvents(kickoff.home(), state, Side.HOME, match.home().managed());
        var away = fromEvents(kickoff.away(), state, Side.AWAY, match.away().managed());
        record(match, "LIVE", home, away);
        journal.afterFixture(match, home, away);
        journal.afterLeagueRound(match);
    }

    private List<Performance> simulate(String email, Match match, Team team, Lineup realLineup) {
        if (realLineup != null) {
            var starters = realLineup.starters().stream().map(CareerOpponentLineupService.Starter::player).toList();
            var candidates = starters.stream().map(player -> new SimulatedGoalAllocator.Candidate(
                    player.snapshotPlayerId(), player.naturalPosition(), player.overallRating())).toList();
            var allocated = goals.allocate(candidates, team.goals(),
                    new SplittableRandom(match.id() ^ Long.rotateLeft(team.id(), 32)));
            return starters.stream().map(player -> new Performance(player.snapshotPlayerId(), player.name(),
                    player.naturalPosition(), 90, allocated.getOrDefault(player.snapshotPlayerId(), 0), null)).toList();
        }
        List<SquadPlayerResponse> squad;
        List<Long> starters;
        if (team.managed()) {
            squad = clubs.getMySquad(email).orElse(List.of());
            if (squad.size() < 11 || squad.stream().noneMatch(player -> player.position().equals("G"))) {
                return List.of();
            }
            if (squad.stream().filter(player -> !player.position().equals("G")).count() < 10) {
                if (team.goals() == 0) {
                    // La coupe rapide pouvait valider ce score sans initialiser le onze du club.
                    return List.of();
                }
                throw new IllegalStateException("L'effectif ne permet pas d'aligner 11 joueurs dont un gardien.");
            }
            starters = lineups.getOrInitializeMyLineup(email).stream().map(slot -> slot.playerId()).toList();
        } else {
            if (!PilotOpponentCatalog.names().contains(team.name())) {
                return List.of();
            }
            squad = LiveMatchSetupService.createOpponentSquad(team.name(), List.of());
            starters = LiveMatchSetupService.selectLineup(squad).starters().stream()
                    .map(LiveMatchEngine.Player::id).toList();
        }

        var selected = squad.stream().filter(player -> starters.contains(player.id())).toList();
        if (selected.size() != 11) {
            throw new IllegalStateException("Onze incomplet pour le relevé du match.");
        }
        var candidates = selected.stream().map(player -> new SimulatedGoalAllocator.Candidate(
                player.id(), player.position(), player.overallRating())).toList();
        var allocated = goals.allocate(candidates, team.goals(),
                new SplittableRandom(match.id() ^ Long.rotateLeft(team.id(), 32)));
        return selected.stream().map(player -> new Performance(player.id(), player.name(), player.position(),
                90, allocated.getOrDefault(player.id(), 0), null)).toList();
    }

    static List<Performance> fromEvents(LiveMatchSessionService.Team team, LiveMatchEngine.State state,
            Side side, boolean managed) {
        Map<Long, Integer> entered = new HashMap<>();
        Map<Long, Integer> minutes = new HashMap<>();
        Map<Long, Integer> scored = new HashMap<>();
        Map<Long, Integer> saves = new HashMap<>();
        for (long player : team.starterIds()) {
            entered.put(player, 0);
        }
        for (var event : state.events()) {
            if (event.side() != side) {
                continue;
            }
            long id = event.playerId();
            switch (event.type()) {
                case GOAL -> scored.merge(id, 1, Integer::sum);
                case SAVE -> saves.merge(id, 1, Integer::sum);
                case SUBSTITUTION, RED_CARD, SECOND_YELLOW_CARD -> {
                    Integer from = entered.remove(id);
                    if (from != null) {
                        minutes.merge(id, event.minute() - from, Integer::sum);
                    }
                    if (event.incomingPlayerId() != null) {
                        entered.put(event.incomingPlayerId(), event.minute());
                    }
                }
                default -> { }
            }
        }
        entered.forEach((id, from) -> minutes.merge(id, state.endMinute() - from, Integer::sum));

        List<Performance> rows = new ArrayList<>();
        for (int slot = 0; slot < team.squad().size(); slot++) {
            var player = team.squad().get(slot);
            long id = player.id();
            if (minutes.containsKey(id) || scored.containsKey(id) || saves.containsKey(id)) {
                // Dans les anciens snapshots, les identifiants adverses évitent les collisions
                // avec l'effectif du joueur. Leur place dans l'effectif généré reste constante.
                long number = managed ? id : team.opponentIdentities().isEmpty() ? slot + 1L
                        : team.opponentIdentities().get(id).snapshotPlayerId();
                rows.add(new Performance(number, player.name(), player.position(), minutes.getOrDefault(id, 0),
                        scored.getOrDefault(id, 0), saves.getOrDefault(id, 0)));
            }
        }
        return List.copyOf(rows);
    }

    private void record(Match match, String source, List<Performance> home, List<Performance> away) {
        if (("LIVE".equals(source) && (home.isEmpty() || away.isEmpty()))
                || (!home.isEmpty() && home.stream().mapToInt(Performance::goals).sum() != match.home().goals())
                || (!away.isEmpty() && away.stream().mapToInt(Performance::goals).sum() != match.away().goals())) {
            throw new IllegalStateException("Le relevé des buteurs ne correspond pas au score officiel.");
        }
        if (store.insert(match, source, home, away)) {
            saveClubGoals(match, home, away);
        }
    }

    private void saveClubGoals(Match match, List<Performance> home, List<Performance> away) {
        var own = match.home().managed() ? home : match.away().managed() ? away : List.<Performance>of();
        for (var player : own) {
            if (player.goals() > 0) {
                legacy.saveGoals(match.id(), player.number(), player.goals());
            }
        }
    }
}
