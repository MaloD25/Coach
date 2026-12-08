package com.malo.coach.calendar;

import java.util.Comparator;
import java.util.List;

import com.malo.coach.calendar.SeasonCalendarPlan.Competition;
import com.malo.coach.calendar.SeasonCalendarPlan.Slot;

/** Counts a conservative maximum by treating every reserved cup and European slot as neutral. */
final class SeasonBoundAudit {
    private SeasonBoundAudit() {
    }

    public static void main(String[] args) {
        var planner = new SeasonCalendarPlanner();
        for (int teams : List.of(18, 20)) {
            int maximum = 0;
            int afterLeague = 0;
            for (int year = 2026; year <= 2125; year++) {
                var calendar = planner.plan(year, teams);
                var slots = calendar.slots().stream()
                        .sorted(Comparator.comparing(Slot::date)
                                .thenComparing(slot -> slot.competition() != Competition.LEAGUE))
                        .toList();
                int streak = 0;
                for (var slot : slots) {
                    if (slot.competition() == Competition.LEAGUE) {
                        streak = 0;
                    } else {
                        streak++;
                        maximum = Math.max(maximum, streak);
                    }
                }
                afterLeague = Math.max(afterLeague, streak);
            }
            System.out.printf("FULL_%d 2026-2125: consecutive=%d afterLeague=%d%n",
                    teams, maximum, afterLeague);
        }
    }
}
