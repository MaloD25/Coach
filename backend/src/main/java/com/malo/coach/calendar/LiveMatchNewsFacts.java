package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.List;

import com.malo.coach.calendar.LiveMatchEngine.Event;
import com.malo.coach.calendar.LiveMatchEngine.Side;

final class LiveMatchNewsFacts {

    private LiveMatchNewsFacts() {
    }

    static List<String> describe(List<Event> events, Side clubSide) {
        int margin = 0;
        int deepestDeficit = 0;
        Event lastGoal = null;
        Event lastEqualizer = null;
        var clubGoals = new ArrayList<Event>();
        Event comebackLead = null;
        Event lastGoAheadGoal = null;
        Event sendingOff = null;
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
                    if (sendingOff == null) {
                        sendingOff = event;
                    }
                }
                default -> { }
            }
        }

        var facts = new ArrayList<String>();
        if (margin > 0 && comebackLead != null) {
            facts.add("Après avoir été mené, le club a renversé le score à la "
                    + comebackLead.minute() + "e minute.");
        } else if (margin == 0 && deepestDeficit <= -2) {
            facts.add("Le club est revenu à hauteur après avoir compté " + (-deepestDeficit) + " buts de retard.");
        }
        if (margin > 0) {
            int goalsAgainst = clubGoals.size() - margin;
            Event winner = clubGoals.get(goalsAgainst);
            if (lastGoAheadGoal != comebackLead && lastGoAheadGoal != winner && lastGoAheadGoal.minute() >= 85) {
                facts.add("Le club a pris un avantage définitif à la " + lastGoAheadGoal.minute() + "e minute.");
            }
            if (winner.minute() >= 85) {
                facts.add("Le but de la victoire a été marqué à la " + winner.minute() + "e minute.");
            }
        }
        if (margin == 0 && lastGoal != null && lastGoal == lastEqualizer && lastGoal.minute() >= 85) {
            facts.add("Le club a égalisé à la " + lastGoal.minute() + "e minute.");
        }
        if (sendingOff != null) {
            String team = sendingOff.side() == clubSide ? "le club" : "l’adversaire";
            facts.add("Un joueur a été expulsé à la " + sendingOff.minute() + "e minute pour " + team + ".");
        }
        return facts;
    }
}
