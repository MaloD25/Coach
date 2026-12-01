package com.malo.coach.calendar;

import java.util.List;

import com.malo.coach.calendar.LiveMatchEngine.Event;
import com.malo.coach.calendar.LiveMatchEngine.EventType;
import com.malo.coach.calendar.LiveMatchEngine.Side;
import com.malo.coach.news.MatchEditorialFacts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LiveMatchNewsFactsTest {
    private Event goal(int minute, Side side) {
        return new Event(minute, side, EventType.GOAL, 1, null);
    }

    private MatchEditorialFacts extract(Side side, Event... events) {
        return LiveMatchNewsFacts.extract(List.of(events), side,
                event -> (event.side() == Side.HOME ? "Domicile " : "Visiteur ") + event.playerId(), false);
    }

    @Test
    void readsComebackAndLateWinnerFromRecordedEvents() {
        var facts = extract(Side.AWAY, goal(10, Side.HOME), goal(80, Side.AWAY),
                new Event(82, Side.HOME, EventType.RED_CARD, 2, null), goal(89, Side.AWAY));
        assertEquals(89, facts.comeback().minute());
        assertEquals(facts.comeback(), facts.lateWinner());
        assertEquals("Visiteur 1", facts.lateWinner().player());
        assertEquals(82, facts.opponentDismissal().minute());
        assertEquals("Domicile 2", facts.opponentDismissal().player());
        assertNull(facts.ownDismissal());
    }

    @Test
    void requiresAnActualLateEqualizerFromTheClub() {
        assertEquals(MatchEditorialFacts.NONE, extract(Side.HOME));
        assertEquals(MatchEditorialFacts.NONE, extract(Side.HOME, goal(31, Side.HOME), goal(89, Side.AWAY)));
        assertEquals(89, extract(Side.HOME, goal(31, Side.AWAY), goal(89, Side.HOME)).lateEqualizer().minute());
    }

    @Test
    void distinguishesComebackFromTheFinalLeadAfterSeveralLeadChanges() {
        var facts = extract(Side.HOME, goal(10, Side.AWAY), goal(30, Side.HOME),
                goal(55, Side.HOME), goal(70, Side.AWAY), goal(89, Side.HOME));
        assertEquals(55, facts.comeback().minute());
        assertEquals(89, facts.lateWinner().minute());
    }

    @Test
    void findsTheWinningGoalEvenWhenTheLateGoalDidNotChangeTheLead() {
        assertEquals(87, extract(Side.HOME, goal(10, Side.HOME), goal(87, Side.HOME),
                goal(90, Side.AWAY)).lateWinner().minute());
    }

    @Test
    void omitsALateGoalThatOnlyExtendsTheFinalLead() {
        assertEquals(MatchEditorialFacts.NONE, extract(Side.HOME, goal(10, Side.HOME), goal(87, Side.HOME)));
    }

    @Test
    void distinguishesALateDefinitiveLeadFromTheDecisiveGoal() {
        var facts = extract(Side.HOME, goal(85, Side.HOME), goal(87, Side.HOME), goal(90, Side.AWAY));
        assertEquals(85, facts.finalLead().minute());
        assertEquals(87, facts.lateWinner().minute());
    }
}
