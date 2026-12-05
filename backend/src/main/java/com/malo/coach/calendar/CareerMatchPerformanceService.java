package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
        boolean published = false;
        for (var match : matches) {
            var home = simulate(email, match, match.home(), realLineups.get(match.home().id()));
            var away = simulate(email, match, match.away(), realLineups.get(match.away().id()));
            if ((home.isEmpty() && away.isEmpty()) || record(match, "QUICK", home, away)) {
                journal.afterFixture(match, home, away);
                published = true;
            }
        }
        if (closesLeagueRound && published) {
            journal.afterLeagueRound(matches.getLast());
        }
    }

    public void recordLive(long fixtureId, LiveMatchSessionService.Kickoff kickoff, LiveMatchEngine.State state) {
        var match = store.findMatch(fixtureId);
        var home = fromEvents(kickoff.home(), state, Side.HOME, match.home().managed());
        var away = fromEvents(kickoff.away(), state, Side.AWAY, match.away().managed());
        if (record(match, "LIVE", home, away)) {
            journal.afterFixture(match, home, away);
            journal.afterLeagueRound(match);
        }
    }

    private List<Performance> simulate(String email, Match match, Team team, Lineup realLineup) {
        if (realLineup != null) {
            return allocateQuickGoals(match, team, realLineup.starters().stream()
                    .map(CareerOpponentLineupService.Starter::player)
                    .map(player -> new QuickPlayer(new PlayerIdentity(player.snapshotPlayerId(), player.catalogPlayerId()),
                            player.name(), player.naturalPosition(), player.overallRating())).toList());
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
        return allocateQuickGoals(match, team, selected.stream()
                .map(player -> new QuickPlayer(new PlayerIdentity(player.id(), team.managed() ? player.id() : null),
                        player.name(), player.position(), player.overallRating())).toList());
    }

    private List<Performance> allocateQuickGoals(Match match, Team team, List<QuickPlayer> starters) {
        var candidates = starters.stream().map(player -> new SimulatedGoalAllocator.Candidate(
                player.identity().memberNumber(), player.position(), player.originalRating())).toList();
        var allocated = goals.allocate(candidates, team.goals(),
                new SplittableRandom(match.id() ^ Long.rotateLeft(team.id(), 32)));
        return starters.stream().map(player -> new Performance(player.identity().memberNumber(), player.name(), player.position(),
                match.extraTime() ? 120 : 90, allocated.getOrDefault(player.identity().memberNumber(), 0), null)).toList();
    }

    static List<Performance> fromEvents(LiveMatchSessionService.Team team, LiveMatchEngine.State state,
            Side side, boolean managed) {
        // Les événements désignent un participant du côté concerné. Le relevé retient
        // ensuite le numéro stable de ce joueur dans l'équipe de carrière.
        var participants = kickoffIdentities(team, managed);
        Map<Long, Integer> entered = new HashMap<>();
        Map<Long, Integer> minutes = new HashMap<>();
        Map<Long, Integer> scored = new HashMap<>();
        Map<Long, Integer> saves = new HashMap<>();
        for (long player : team.starterIds()) {
            requireParticipant(participants, player);
            entered.put(player, 0);
        }
        for (var event : state.events()) {
            if (event.side() != side) {
                continue;
            }
            long id = event.playerId();
            requireParticipant(participants, id);
            switch (event.type()) {
                case GOAL -> scored.merge(id, 1, Integer::sum);
                case SAVE -> saves.merge(id, 1, Integer::sum);
                case SUBSTITUTION, RED_CARD, SECOND_YELLOW_CARD -> {
                    Integer from = entered.remove(id);
                    if (from != null) {
                        minutes.merge(id, event.minute() - from, Integer::sum);
                    }
                    if (event.incomingPlayerId() != null) {
                        requireParticipant(participants, event.incomingPlayerId());
                        entered.put(event.incomingPlayerId(), event.minute());
                    }
                }
                default -> { }
            }
        }
        entered.forEach((id, from) -> minutes.merge(id, state.endMinute() - from, Integer::sum));

        List<Performance> rows = new ArrayList<>();
        for (var player : team.squad()) {
            long id = player.id();
            if (minutes.containsKey(id) || scored.containsKey(id) || saves.containsKey(id)) {
                long number = participants.get(id).memberNumber();
                rows.add(new Performance(number, player.name(), player.position(), minutes.getOrDefault(id, 0),
                        scored.getOrDefault(id, 0), saves.getOrDefault(id, 0)));
            }
        }
        return List.copyOf(rows);
    }

    private static Map<Long, PlayerIdentity> kickoffIdentities(LiveMatchSessionService.Team team, boolean managed) {
        var participants = new HashMap<Long, PlayerIdentity>();
        var numbers = new HashSet<Long>();
        for (int slot = 0; slot < team.squad().size(); slot++) {
            long id = team.squad().get(slot).id();
            PlayerIdentity identity;
            if (managed) {
                identity = new PlayerIdentity(id, id);
            } else if (team.opponentIdentities().isEmpty()) {
                // L'ordre de l'effectif généré est le seul identifiant stable du pilote en direct.
                identity = new PlayerIdentity(slot + 1L, null);
            } else {
                var realPlayer = team.opponentIdentities().get(id);
                if (realPlayer == null) {
                    throw new IllegalStateException("Identité du participant adverse absente du coup d'envoi : " + id);
                }
                identity = new PlayerIdentity(realPlayer.snapshotPlayerId(), realPlayer.catalogPlayerId());
            }
            if (participants.putIfAbsent(id, identity) != null || !numbers.add(identity.memberNumber())) {
                throw new IllegalStateException("Un joueur apparaît plusieurs fois dans le relevé de la même équipe.");
            }
        }
        return participants;
    }

    private static void requireParticipant(Map<Long, PlayerIdentity> participants, long id) {
        if (!participants.containsKey(id)) {
            throw new IllegalStateException("Participant inconnu dans les événements de l'équipe : " + id);
        }
    }

    private boolean record(Match match, String source, List<Performance> home, List<Performance> away) {
        if (("LIVE".equals(source) && (home.isEmpty() || away.isEmpty()))
                || (!home.isEmpty() && home.stream().mapToInt(Performance::goals).sum() != match.home().goals())
                || (!away.isEmpty() && away.stream().mapToInt(Performance::goals).sum() != match.away().goals())) {
            throw new IllegalStateException("Le relevé des buteurs ne correspond pas au score officiel.");
        }
        if (!store.insert(match, source, home, away)) {
            return false;
        }
        saveClubGoals(match, home, away);
        return true;
    }

    private void saveClubGoals(Match match, List<Performance> home, List<Performance> away) {
        var own = match.home().managed() ? home : match.away().managed() ? away : List.<Performance>of();
        for (var player : own) {
            if (player.goals() > 0) {
                legacy.saveGoals(match.id(), player.number(), player.goals());
            }
        }
    }

    private record PlayerIdentity(long memberNumber, Long catalogPlayerId) {
        PlayerIdentity {
            if (memberNumber <= 0 || (catalogPlayerId != null && catalogPlayerId <= 0)) {
                throw new IllegalStateException("Identité de joueur invalide dans le relevé.");
            }
        }
    }

    private record QuickPlayer(PlayerIdentity identity, String name, String position, int originalRating) {
    }
}
