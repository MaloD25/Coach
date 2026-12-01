package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import com.malo.coach.calendar.LiveMatchEngine.Event;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.club.SquadPlayerResponse;
import com.malo.coach.news.MatchEditorialFacts;
import com.malo.coach.news.MatchEditorialFacts.Moment;

final class LiveMatchNewsFacts {

    private LiveMatchNewsFacts() {
    }

    static MatchEditorialFacts fromMatch(LiveMatchSessionService.Kickoff kickoff, LiveMatchEngine.State state) {
        boolean home = kickoff.fixture().playerAtHome();
        Side side = home ? Side.HOME : Side.AWAY;
        var own = home ? kickoff.home() : kickoff.away();
        var opponent = home ? kickoff.away() : kickoff.home();
        boolean wonOnScore = home ? state.homeGoals() > state.awayGoals() : state.awayGoals() > state.homeGoals();
        boolean upset = wonOnScore && own.effectiveStarters() != null
                && opponent.effectiveStarters() != null
                && averageRating(opponent) - averageRating(own) >= 5;
        return extract(state.events(), side, event -> {
            var squad = event.side() == side ? own.squad() : opponent.squad();
            return squad.stream().filter(player -> player.id() == event.playerId())
                    .map(SquadPlayerResponse::name).findFirst().orElse(null);
        }, upset);
    }

    private static double averageRating(LiveMatchSessionService.Team team) {
        return team.effectiveStarters().stream().mapToInt(LiveMatchEngine.Player::rating)
                .average().orElseThrow();
    }

    static MatchEditorialFacts extract(List<Event> events, Side clubSide,
            Function<Event, String> playerName, boolean upset) {
        int margin = 0;
        int deepestDeficit = 0;
        Event lastGoal = null;
        Event lastEqualizer = null;
        var clubGoals = new ArrayList<Event>();
        Event comebackLead = null;
        Event lastGoAheadGoal = null;
        Event ownSendingOff = null;
        Event opponentSendingOff = null;
        int dismissals = 0;
        for (var event : events) {
            switch (event.type()) {
                case GOAL -> {
                    int previousMargin = margin;
                    boolean clubGoal = event.side() == clubSide;
                    margin += clubGoal ? 1 : -1;
                    deepestDeficit = Math.min(deepestDeficit, margin);
                    lastGoal = event;
                    if (clubGoal) {
                        clubGoals.add(event);
                    }
                    if (clubGoal && margin == 0) {
                        lastEqualizer = event;
                    }
                    if (clubGoal && previousMargin == 0) {
                        lastGoAheadGoal = event;
                        if (deepestDeficit < 0 && comebackLead == null) {
                            comebackLead = event;
                        }
                    }
                }
                case RED_CARD, SECOND_YELLOW_CARD -> {
                    if (event.side() == clubSide) {
                        dismissals++;
                        if (ownSendingOff == null) {
                            ownSendingOff = event;
                        }
                    } else if (opponentSendingOff == null) {
                        opponentSendingOff = event;
                    }
                }
                default -> { }
            }
        }

        Event winner = margin > 0 ? clubGoals.get(clubGoals.size() - margin) : null;
        Event lateWinner = winner != null && winner.minute() >= 85 ? winner : null;
        Event lateLead = margin > 0 && lastGoAheadGoal != comebackLead && lastGoAheadGoal != winner
                && lastGoAheadGoal.minute() >= 85 ? lastGoAheadGoal : null;
        Event equalizer = margin == 0 && lastGoal != null && lastGoal == lastEqualizer
                && lastGoal.minute() >= 85 ? lastGoal : null;
        return new MatchEditorialFacts(moment(margin > 0 ? comebackLead : null, playerName),
                moment(lateLead, playerName), moment(lateWinner, playerName), moment(equalizer, playerName),
                moment(ownSendingOff, playerName), moment(opponentSendingOff, playerName),
                dismissals, margin == 0 ? -deepestDeficit : 0, upset);
    }

    private static Moment moment(Event event, Function<Event, String> playerName) {
        return event == null ? null : new Moment(event.minute(), playerName.apply(event));
    }
}
