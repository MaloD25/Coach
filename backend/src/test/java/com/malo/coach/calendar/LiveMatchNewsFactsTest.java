package com.malo.coach.calendar;

import java.util.List;

import com.malo.coach.calendar.LiveMatchEngine.Event;
import com.malo.coach.calendar.LiveMatchEngine.EventType;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LiveMatchNewsFactsTest {

    private Event goal(int minute, Side side) {
        return new Event(minute, side, EventType.GOAL, 1, null);
    }

    @Test
    void readsComebackAndLateWinnerFromRecordedEvents() {
        var facts = LiveMatchNewsFacts.describe(List.of(
                goal(10, Side.HOME), goal(80, Side.AWAY),
                new Event(82, Side.HOME, EventType.RED_CARD, 2, null),
                goal(89, Side.AWAY)), Side.AWAY);
        assertEquals(3, facts.size());
        assertTrue(facts.get(0).contains("renversé le score à la 89e"));
        assertTrue(facts.get(1).contains("but de la victoire"));
        assertTrue(facts.get(2).contains("expulsé à la 82e"));
    }

    @Test
    void requiresAnActualLateEqualizerFromTheClub() {
        assertTrue(LiveMatchNewsFacts.describe(List.of(), Side.HOME).isEmpty());
        assertTrue(LiveMatchNewsFacts.describe(List.of(goal(31, Side.HOME), goal(89, Side.AWAY)),
                Side.HOME).isEmpty());
        assertTrue(LiveMatchNewsFacts.describe(List.of(goal(31, Side.AWAY), goal(89, Side.HOME)),
                Side.HOME).getFirst().contains("égalisé à la 89e"));
    }
    @Test
    void distinguishesComebackFromTheFinalLeadAfterSeveralLeadChanges() {
        var facts = LiveMatchNewsFacts.describe(List.of(goal(10, Side.AWAY), goal(30, Side.HOME),
                goal(55, Side.HOME), goal(70, Side.AWAY), goal(89, Side.HOME)), Side.HOME);
        assertEquals(2, facts.size());
        assertTrue(facts.getFirst().contains("renversé le score à la 55e"));
        assertTrue(facts.getLast().contains("victoire a été marqué à la 89e"));
    }

    @Test
    void findsTheWinningGoalEvenWhenTheLateGoalDidNotChangeTheLead() {
        var facts = LiveMatchNewsFacts.describe(List.of(goal(10, Side.HOME), goal(87, Side.HOME),
                goal(90, Side.AWAY)), Side.HOME);
        assertEquals(1, facts.size());
        assertTrue(facts.getFirst().contains("victoire a été marqué à la 87e"));
    }

    @Test
    void omitsALateGoalThatOnlyExtendsTheFinalLead() {
        assertTrue(LiveMatchNewsFacts.describe(List.of(goal(10, Side.HOME), goal(87, Side.HOME)),
                Side.HOME).isEmpty());
    }
    @Test
    void distinguishesALateDefinitiveLeadFromTheDecisiveGoal() {
        var facts = LiveMatchNewsFacts.describe(List.of(goal(85, Side.HOME), goal(87, Side.HOME),
                goal(90, Side.AWAY)), Side.HOME);
        assertEquals(2, facts.size());
        assertTrue(facts.getFirst().contains("avantage définitif à la 85e"));
        assertTrue(facts.getLast().contains("victoire a été marqué à la 87e"));
    }
}
