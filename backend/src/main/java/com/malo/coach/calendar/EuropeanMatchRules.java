package com.malo.coach.calendar;

import com.malo.coach.calendar.LiveMatchEngine.EventType;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.calendar.LiveMatchEngine.State;
import com.malo.coach.calendar.MatchScoreSimulator.Score;
import com.malo.coach.calendar.NationalCupMatchResolver.PenaltyScore;

import java.util.Random;

record EuropeanMatchRules(boolean neutral, boolean decisive, int previousHome, int previousAway) {
    static final int EXTRA_TIME_PERIOD = 15;
    static final int EXTRA_TIME_MINUTES = 2 * EXTRA_TIME_PERIOD;

    boolean tied(Score score) {
        return decisive && previousHome + score.homeGoals() == previousAway + score.awayGoals();
    }

    Score regulation(State state, int regulationEnd) {
        return new Score(goals(state, Side.HOME, regulationEnd), goals(state, Side.AWAY, regulationEnd));
    }

    private static int goals(State state, Side side, int regulationEnd) {
        return (int) state.events().stream().filter(event -> event.type() == EventType.GOAL
                && event.side() == side && event.minute() <= regulationEnd).count();
    }

    Result finish(Score regulation, Score extraTime, Random random) {
        if (tied(regulation) != (extraTime != null)) {
            throw new IllegalStateException("Le score des prolongations ne correspond pas au cumul réglementaire.");
        }
        PenaltyScore penalties = null;
        if (extraTime != null && previousHome + regulation.homeGoals() + extraTime.homeGoals()
                == previousAway + regulation.awayGoals() + extraTime.awayGoals()) {
            penalties = new NationalCupMatchResolver().resolve(0, 0, random).shootout();
        }
        return new Result(regulation, extraTime, penalties);
    }

    record Result(Score regulation, Score extraTime, PenaltyScore shootout) {
        int homeGoals() {
            return regulation.homeGoals() + (extraTime == null ? 0 : extraTime.homeGoals());
        }

        int awayGoals() {
            return regulation.awayGoals() + (extraTime == null ? 0 : extraTime.awayGoals());
        }
    }
}
