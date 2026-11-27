package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.malo.coach.calendar.LiveMatchEngine.EventType;
import com.malo.coach.calendar.LiveMatchEngine.Lineup;
import com.malo.coach.calendar.LiveMatchEngine.Player;
import com.malo.coach.calendar.LiveMatchEngine.Role;
import com.malo.coach.calendar.LiveMatchEngine.Side;

import static com.malo.coach.calendar.LiveMatchEngine.EventType;
import static com.malo.coach.calendar.LiveMatchEngine.Lineup;
import static com.malo.coach.calendar.LiveMatchEngine.Player;
import static com.malo.coach.calendar.LiveMatchEngine.Role;
import static com.malo.coach.calendar.LiveMatchEngine.Side;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveMatchEngineTest {

    private final LiveMatchEngine engine = new LiveMatchEngine();

    @Test
    void startsWithoutAResultAndStopsAtMinuteNinety() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        assertEquals(0, kickoff.minute());
        assertEquals(0, kickoff.homeGoals());
        assertEquals(0, kickoff.awayGoals());
        assertFalse(kickoff.finished());
        assertTrue(kickoff.events().isEmpty());

        var end = engine.advance(kickoff, Integer.MAX_VALUE, new Random(42));
        assertEquals(90, end.minute());
        assertTrue(end.finished());
        assertSame(end, engine.advance(end, 4, scriptedRandom()));
    }

    @Test
    void attributesAGoalToTheShooterAndASaveToTheOpposingKeeper() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        var firstTwo = engine.advance(kickoff, 2, scriptedRandom(0.01, 0.30, 0.01, 0.10));
        assertEquals(2, firstTwo.events().size());
        var save = firstTwo.events().get(0);
        assertEquals(1, save.minute());
        assertEquals(EventType.SAVE, save.type());
        assertEquals(Side.AWAY, save.side());
        assertEquals(101L, save.playerId());

        var goal = firstTwo.events().get(1);
        assertEquals(2, goal.minute());
        assertEquals(EventType.GOAL, goal.type());
        assertEquals(Side.HOME, goal.side());
        assertEquals(2L, goal.playerId());
        assertEquals(1, firstTwo.homeGoals());
        assertEquals(0, firstTwo.awayGoals());
    }

    @Test
    void attributesAnAwayGoalToTheAwayTeam() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        var played = engine.advance(kickoff, 1, scriptedRandom(0.10, 0.05));

        assertEquals(0, played.homeGoals());
        assertEquals(1, played.awayGoals());
        assertEquals(102L, played.events().getFirst().playerId());
    }

    @Test
    void aSubstitutionChangesTheNextChanceWithoutRewritingEarlierMinutes() {
        var kickoff = engine.start(lineup(0, 55), lineup(100, 75));
        var firstMinute = engine.advance(kickoff, 1, scriptedRandom(0.01, 0.5));
        var changed = engine.substitute(firstMinute, Side.HOME, 2, 12);

        assertEquals(1, changed.minute());
        assertEquals(firstMinute.events().getFirst(), changed.events().getFirst());
        assertEquals(12L, changed.home().starters().get(1).id());
        assertEquals(2L, firstMinute.home().starters().get(1).id());
        assertTrue(changed.home().bench().isEmpty());

        var replacement = changed.events().get(1);
        assertEquals(EventType.SUBSTITUTION, replacement.type());
        assertEquals(2L, replacement.playerId());
        assertEquals(Long.valueOf(12L), replacement.incomingPlayerId());

        // Avec le même tirage, le remplaçant à 90 marque, le titulaire à 55 non.
        var withoutChange = engine.advance(firstMinute, 1, scriptedRandom(0.01, 0.22));
        var withChange = engine.advance(changed, 1, scriptedRandom(0.01, 0.22));
        assertEquals(0, withoutChange.homeGoals());
        assertEquals(1, withChange.homeGoals());
        assertEquals(12L, withChange.events().getLast().playerId());
    }

    @Test
    void refusesAnInvalidReplacementAndRefusesChangesAtFullTime() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        assertThrows(IllegalArgumentException.class, () -> engine.substitute(kickoff, Side.HOME, 2, 3));
        assertThrows(IllegalArgumentException.class, () -> engine.substitute(kickoff, Side.HOME, 99, 12));

        var changed = engine.substitute(kickoff, Side.HOME, 2, 12);
        assertThrows(IllegalArgumentException.class, () -> engine.substitute(changed, Side.HOME, 12, 2));

        var end = engine.advance(kickoff, 90, new Random(42));
        assertThrows(IllegalStateException.class, () -> engine.substitute(end, Side.HOME, 2, 12));
    }

    @Test
    void producesTheSameMatchByAdvancingOneMinuteAtATimeOrToFullTime() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        var liveRandom = new Random(79);
        var incremental = kickoff;
        for (int i = 0; i < 90; i++) {
            incremental = engine.advance(incremental, 1, liveRandom);
        }

        var skipped = engine.advance(kickoff, 90, new Random(79));
        assertFalse(skipped.events().isEmpty());
        assertEquals(skipped, incremental);
    }

    @Test
    void refusesAnInvalidLineupOrANonPositiveStep() {
        var home = lineup(0, 75);
        var kickoff = engine.start(home, lineup(100, 75));
        assertThrows(IllegalArgumentException.class, () -> engine.advance(kickoff, 0, scriptedRandom()));
        assertThrows(IllegalArgumentException.class,
                () -> new Lineup(home.starters(), List.of(home.starters().getFirst())));
        assertThrows(IllegalArgumentException.class, () -> new Lineup(home.starters().subList(1, 11), List.of()));
    }

    @Test
    void aFieldPlayerCanKeepGoalButIsMoreLikelyToConcede() {
        var kickoff = engine.start(lineup(0, 75), lineup(100, 75));
        var normal = engine.advance(kickoff, 1, scriptedRandom(0.01, 0.30));
        assertEquals(EventType.SAVE, normal.events().getLast().type());

        var changed = engine.substitute(kickoff, Side.AWAY, 101, 112);
        assertEquals(112L, changed.away().goalkeeperId());

        var played = engine.advance(changed, 1, scriptedRandom(0.01, 0.30));
        assertEquals(EventType.GOAL, played.events().getLast().type());
        assertEquals(1, played.homeGoals());
    }

    @Test
    void limitsEachTeamToFiveSubstitutions() {
        var home = lineup(0, 75);
        var bench = new ArrayList<Player>();
        for (int id = 12; id <= 17; id++) {
            bench.add(new Player(id, Role.FORWARD, 75));
        }
        var state = engine.start(new Lineup(home.starters(), bench), lineup(100, 75));

        for (int i = 0; i < 5; i++) {
            state = engine.substitute(state, Side.HOME, 2 + i, 12 + i);
        }

        var atLimit = state;
        assertEquals(0, atLimit.substitutionsRemaining(Side.HOME));
        assertEquals(5, atLimit.substitutionsRemaining(Side.AWAY));
        assertThrows(IllegalArgumentException.class,
                () -> engine.substitute(atLimit, Side.HOME, 7, 17));
    }

    @Test
    void higherRatedForwardShootsMoreOften() {

        var attackers = List.of(
                new Player(1L, Role.FORWARD, 90),
                new Player(2L, Role.FORWARD, 70));

        var random = new Random(2026);

        int strongShots = 0;
        int weakShots = 0;

        for (int i = 0; i < 10_000; i++) {

            var shooter = LiveMatchEngine.selectShooter(
                    attackers, random);

            if (shooter.id() == 1L) {
                strongShots++;
            } else {
                weakShots++;
            }
        }

        assertEquals(10_000, strongShots + weakShots);

        assertTrue(
                strongShots > weakShots * 1.25,
                "Le meilleur attaquant doit tirer plus souvent.");
    }

    @Test
    void forwardShootsMoreOftenThanMidfielderAtSameRating() {

        var attackers = List.of(
                new Player(1L, Role.FORWARD, 80),
                new Player(2L, Role.MIDFIELDER, 80));

        var random = new Random(2026);

        int forwardShots = 0;
        int midfielderShots = 0;

        for (int i = 0; i < 10_000; i++) {

            var shooter = LiveMatchEngine.selectShooter(
                    attackers, random);

            if (shooter.id() == 1L) {
                forwardShots++;
            } else {
                midfielderShots++;
            }
        }

        assertTrue(
                forwardShots > midfielderShots * 1.5,
                "L'attaquant doit être privilégié.");
    }

    @Test
    void strongerGoalkeeperConcedesFewerGoalsAndSavesMoreShots() {

        var attackingTeam = lineup(0, 75);

        var weakKeeperTeam = lineupWithGoalkeeperRating(100, 55);

        var strongKeeperTeam = lineupWithGoalkeeperRating(100, 95);

        var weakRandom = new Random(2026);
        var strongRandom = new Random(2026);

        int weakGoalsConceded = 0;
        int strongGoalsConceded = 0;

        long weakSaves = 0;
        long strongSaves = 0;

        int simulations = 3000;

        for (int i = 0; i < simulations; i++) {

            // Match contre le gardien noté 55.
            var weakResult = engine.advance(
                    engine.start(attackingTeam, weakKeeperTeam),
                    90,
                    weakRandom);

            // Match contre le gardien noté 95.
            var strongResult = engine.advance(
                    engine.start(attackingTeam, strongKeeperTeam),
                    90,
                    strongRandom);

            weakGoalsConceded += weakResult.homeGoals();

            strongGoalsConceded += strongResult.homeGoals();

            weakSaves += weakResult.events().stream()
                    .filter(event -> event.type() == EventType.SAVE
                            && event.side() == Side.AWAY)
                    .count();

            strongSaves += strongResult.events().stream()
                    .filter(event -> event.type() == EventType.SAVE
                            && event.side() == Side.AWAY)
                    .count();
        }

        // Le meilleur gardien doit encaisser moins de buts.
        assertTrue(
                strongGoalsConceded < weakGoalsConceded * 0.75,
                "Le gardien noté 95 doit encaisser nettement moins de buts.");

        // Comparer le pourcentage d'arrêts sur les tirs cadrés.
        double weakSaveRate = (double) weakSaves
                / (weakSaves + weakGoalsConceded);

        double strongSaveRate = (double) strongSaves
                / (strongSaves + strongGoalsConceded);

        assertTrue(
                strongSaveRate > weakSaveRate + 0.08,
                "Le meilleur gardien doit avoir un meilleur taux d'arrêts.");
    }

    private static Lineup lineupWithGoalkeeperRating(
            long offset,
            int goalkeeperRating) {

        var original = lineup(offset, 75);

        var starters = new ArrayList<>(original.starters());

        starters.set(
                0,
                new Player(
                        offset + 1,
                        Role.GOALKEEPER,
                        goalkeeperRating));

        return new Lineup(starters, original.bench());
    }

    private static Lineup lineup(long offset, int forwardRating) {
        List<Player> starters = new ArrayList<>();
        starters.add(new Player(offset + 1, Role.GOALKEEPER, 75));
        starters.add(new Player(offset + 2, Role.FORWARD, forwardRating));
        for (int i = 3; i <= 11; i++) {
            starters.add(new Player(offset + i, i <= 6 ? Role.DEFENDER : Role.MIDFIELDER, 75));
        }
        return new Lineup(starters, List.of(new Player(offset + 12, Role.FORWARD, 90)));
    }

    private static Random scriptedRandom(double... draws) {
        var values = Arrays.copyOf(draws, draws.length);
        return new Random(0) {
            private int index;

            @Override
            public double nextDouble() {
                if (index >= values.length) {
                    throw new AssertionError("Un tirage supplémentaire a été effectué.");
                }
                return values[index++];
            }

            @Override
            public int nextInt(int bound) {
                assertTrue(bound > 0);
                return 0;
            }
        };
    }

    @Test
    void substitutionUsesEffectiveRatingWithoutChangingOriginalPlayer() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        // Joueur 12 : attaquant noté 90 sur le banc.
        // Il entre au milieu avec une note effective de 78.
        var effectiveIncoming = new Player(
                12L,
                Role.MIDFIELDER,
                78);

        var updated = engine.substitute(
                kickoff,
                Side.HOME,
                2L,
                12L,
                effectiveIncoming);

        var newStarter = updated.home()
                .starters()
                .get(1);

        assertEquals(12L, newStarter.id());
        assertEquals(78, newStarter.rating());
        assertEquals(Role.MIDFIELDER, newStarter.role());

        // Le joueur original sur le banc était noté 90.
        assertEquals(
                90,
                kickoff.home().bench().getFirst().rating());

        // L'ancien état du match reste inchangé.
        assertEquals(
                75,
                kickoff.home().starters().get(1).rating());

        assertTrue(updated.home().bench().isEmpty());
    }

    @Test
    void refusesEffectiveRatingForAnotherPlayer() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var wrongPlayer = new Player(
                999L,
                Role.MIDFIELDER,
                78);

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.substitute(
                        kickoff,
                        Side.HOME,
                        2L,
                        12L,
                        wrongPlayer));
    }

    @Test
    void dismissesAPlayerWithoutReturningHimToTheBench() {

        var original = lineup(0, 75);

        var updated = original.dismiss(2L);

        assertEquals(10, updated.starters().size());

        assertFalse(updated.starters().stream()
                .anyMatch(player -> player.id() == 2L));

        assertFalse(updated.bench().stream()
                .anyMatch(player -> player.id() == 2L));

        assertEquals(original.bench(), updated.bench());

        // L'état original reste intact.
        assertEquals(11, original.starters().size());

        assertEquals(
                original.goalkeeperId(),
                updated.goalkeeperId());
    }

    @Test
    void refusesToDismissAnInactivePlayer() {

        var original = lineup(0, 75);

        var updated = original.dismiss(2L);

        assertThrows(
                IllegalArgumentException.class,
                () -> updated.dismiss(2L));

        // Le joueur 12 est sur le banc.
        assertThrows(
                IllegalArgumentException.class,
                () -> original.dismiss(12L));

        // Le joueur 999 n'existe pas dans l'équipe.
        assertThrows(
                IllegalArgumentException.class,
                () -> original.dismiss(999L));
    }

    @Test
    void assignsANewGoalkeeperWhenTheCurrentOneIsDismissed() {

        var original = lineup(0, 75);

        long dismissedKeeperId = original.goalkeeperId();

        var updated = original.dismiss(dismissedKeeperId);

        assertEquals(10, updated.starters().size());

        assertTrue(
                updated.goalkeeperId() != dismissedKeeperId);

        assertTrue(updated.starters().stream()
                .anyMatch(player -> player.id() == updated.goalkeeperId()));

        assertEquals(original.bench(), updated.bench());
    }

    @Test
    void refusesToStartAMatchWithFewerThanElevenPlayers() {

        var reducedHome = lineup(0, 75).dismiss(2L);

        var away = lineup(100, 75);

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.start(reducedHome, away));
    }

    @Test
    void supportsSevenActivePlayersButNotFewer() {

        var reduced = lineup(0, 75)
                .dismiss(2L)
                .dismiss(3L)
                .dismiss(4L)
                .dismiss(5L);

        assertEquals(7, reduced.starters().size());

        assertThrows(
                IllegalStateException.class,
                () -> reduced.dismiss(6L));
    }

    @Test
    void firstYellowCardDoesNotDismissThePlayer() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var updated = engine.advanceWithCard(
                kickoff,
                Side.HOME,
                2L,
                EventType.YELLOW_CARD);

        assertEquals(1, updated.minute());
        assertEquals(11, updated.home().starters().size());

        assertEquals(1,
                updated.yellowCardsFor(Side.HOME, 2L));

        assertFalse(updated.isDismissed(Side.HOME, 2L));

        assertEquals(
                EventType.YELLOW_CARD,
                updated.events().getLast().type());

        assertEquals(2L,
                updated.events().getLast().playerId());

        assertEquals(5,
                updated.substitutionsRemaining(Side.HOME));

        assertEquals(0,
                kickoff.yellowCardsFor(Side.HOME, 2L));
    }

    @Test
    void secondYellowCardDismissesThePlayerExactlyOnce() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var firstYellow = engine.advanceWithCard(
                kickoff,
                Side.HOME,
                2L,
                EventType.YELLOW_CARD);

        var secondYellow = engine.advanceWithCard(
                firstYellow,
                Side.HOME,
                2L,
                EventType.YELLOW_CARD);

        assertEquals(2, secondYellow.minute());

        assertEquals(10,
                secondYellow.home().starters().size());

        assertEquals(11,
                secondYellow.away().starters().size());

        assertEquals(2,
                secondYellow.yellowCardsFor(Side.HOME, 2L));

        assertTrue(secondYellow.isDismissed(Side.HOME, 2L));

        assertEquals(
                EventType.SECOND_YELLOW_CARD,
                secondYellow.events().getLast().type());

        assertEquals(2, secondYellow.events().size());

        assertEquals(1L, secondYellow.events().stream()
                .filter(event -> event.type() == EventType.SECOND_YELLOW_CARD
                        || event.type() == EventType.RED_CARD)
                .count());

        assertEquals(5,
                secondYellow.substitutionsRemaining(Side.HOME));
    }

    @Test
    void directRedCardImmediatelyDismissesThePlayer() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var updated = engine.advanceWithCard(
                kickoff,
                Side.AWAY,
                102L,
                EventType.RED_CARD);

        assertEquals(10, updated.away().starters().size());
        assertEquals(11, updated.home().starters().size());

        assertTrue(updated.isDismissed(Side.AWAY, 102L));

        assertEquals(0,
                updated.yellowCardsFor(Side.AWAY, 102L));

        assertEquals(
                EventType.RED_CARD,
                updated.events().getLast().type());

        assertEquals(Side.AWAY,
                updated.events().getLast().side());

        assertEquals(102L,
                updated.events().getLast().playerId());
    }

    @Test
    void directRedAfterYellowRemainsADirectRedCard() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var warned = engine.advanceWithCard(
                kickoff,
                Side.HOME,
                2L,
                EventType.YELLOW_CARD);

        var dismissed = engine.advanceWithCard(
                warned,
                Side.HOME,
                2L,
                EventType.RED_CARD);

        assertEquals(1,
                dismissed.yellowCardsFor(Side.HOME, 2L));

        assertTrue(dismissed.isDismissed(Side.HOME, 2L));

        assertEquals(
                EventType.RED_CARD,
                dismissed.events().getLast().type());

        assertEquals(10,
                dismissed.home().starters().size());
    }

    @Test
    void refusesToSanctionOrReplaceADismissedPlayer() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var dismissed = engine.advanceWithCard(
                kickoff,
                Side.HOME,
                2L,
                EventType.RED_CARD);

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.advanceWithCard(
                        dismissed,
                        Side.HOME,
                        2L,
                        EventType.YELLOW_CARD));

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.substitute(
                        dismissed,
                        Side.HOME,
                        2L,
                        12L));
    }

    @Test
    void refusesInvalidDisciplinaryEvents() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        // Le joueur 12 est sur le banc.
        assertThrows(
                IllegalArgumentException.class,
                () -> engine.advanceWithCard(
                        kickoff,
                        Side.HOME,
                        12L,
                        EventType.YELLOW_CARD));

        // Le deuxième jaune doit être déterminé par le moteur.
        assertThrows(
                IllegalArgumentException.class,
                () -> engine.advanceWithCard(
                        kickoff,
                        Side.HOME,
                        2L,
                        EventType.SECOND_YELLOW_CARD));

        // Un but n'est pas un événement disciplinaire.
        assertThrows(
                IllegalArgumentException.class,
                () -> engine.advanceWithCard(
                        kickoff,
                        Side.HOME,
                        2L,
                        EventType.GOAL));

        var finished = engine.advance(
                kickoff,
                90,
                new Random(42));

        assertThrows(
                IllegalStateException.class,
                () -> engine.advanceWithCard(
                        finished,
                        Side.HOME,
                        2L,
                        EventType.RED_CARD));
    }

    @Test
    void generatesAYellowCardDuringSimulation() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var updated = engine.advance(
                kickoff,
                1,
                scriptedRandom(0.97));

        assertEquals(1, updated.minute());
        assertEquals(1, updated.events().size());

        assertEquals(
                EventType.YELLOW_CARD,
                updated.events().getFirst().type());

        assertEquals(11, updated.home().starters().size());

        assertEquals(1,
                updated.yellowCardsFor(Side.HOME, 1L));
    }

    @Test
    void generatesADirectRedCardDuringSimulation() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var updated = engine.advance(
                kickoff,
                1,
                scriptedRandom(0.999));

        assertEquals(1, updated.minute());

        assertEquals(
                EventType.RED_CARD,
                updated.events().getFirst().type());

        assertEquals(10, updated.home().starters().size());

        assertTrue(updated.isDismissed(Side.HOME, 1L));

        assertEquals(11, updated.away().starters().size());
    }

    @Test
    void dismissesAPlayerAfterTwoYellowCardsAndContinuesPlaying() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var updated = engine.advance(
                kickoff,
                3,
                scriptedRandom(
                        0.97,
                        0.97,
                        0.01,
                        0.10));

        assertEquals(3, updated.minute());
        assertEquals(3, updated.events().size());

        assertEquals(
                EventType.YELLOW_CARD,
                updated.events().get(0).type());

        assertEquals(
                EventType.SECOND_YELLOW_CARD,
                updated.events().get(1).type());

        assertEquals(
                EventType.GOAL,
                updated.events().get(2).type());

        assertEquals(10, updated.home().starters().size());

        assertTrue(updated.isDismissed(Side.HOME, 1L));

        assertTrue(
                updated.events().get(2).playerId() != 1L);

        assertEquals(1, updated.homeGoals());
    }

    @Test
    void generatesCardsDuringStoppageTime() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75),
                96);

        var beforeEnd = new LiveMatchEngine.State(
                95,
                kickoff.home(),
                kickoff.away(),
                kickoff.events(),
                kickoff.endMinute());

        var updated = engine.advance(
                beforeEnd,
                1,
                scriptedRandom(0.97));

        assertEquals(96, updated.minute());
        assertTrue(updated.finished());

        assertEquals(
                EventType.YELLOW_CARD,
                updated.events().getLast().type());

        assertEquals(
                96,
                updated.events().getLast().minute());
    }

    @Test
    void continuesSimulationWhenAnotherDismissalIsNotSupported() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var current = kickoff;

        for (long playerId = 2; playerId <= 5; playerId++) {

            current = engine.advanceWithCard(
                    current,
                    Side.HOME,
                    playerId,
                    EventType.RED_CARD);
        }

        assertEquals(7, current.home().starters().size());

        var updated = engine.advance(
                current,
                1,
                scriptedRandom(0.999));

        assertEquals(5, updated.minute());
        assertEquals(7, updated.home().starters().size());
        assertEquals(4, updated.events().size());
    }

    @Test
    void numericalDisadvantageReducesAttackingChances() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var reduced = engine.advanceWithCard(
                kickoff,
                Side.HOME,
                3L,
                EventType.RED_CARD);

        var normal = engine.advance(
                kickoff,
                1,
                scriptedRandom(0.07, 0.10));

        var disadvantaged = engine.advance(
                reduced,
                1,
                scriptedRandom(0.07, 0.10));

        assertEquals(1, normal.homeGoals());

        assertEquals(0, disadvantaged.homeGoals());
        assertEquals(1, disadvantaged.awayGoals());

        assertEquals(10,
                disadvantaged.home().starters().size());
    }

    @Test
    void numericalAdvantageIncreasesAttackingChances() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var reducedAway = engine.advanceWithCard(
                kickoff,
                Side.AWAY,
                103L,
                EventType.RED_CARD);

        var normal = engine.advance(
                kickoff,
                1,
                scriptedRandom(0.085, 0.10));

        var advantaged = engine.advance(
                reducedAway,
                1,
                scriptedRandom(0.085, 0.10));

        assertEquals(0, normal.homeGoals());
        assertEquals(1, normal.awayGoals());

        assertEquals(1, advantaged.homeGoals());
        assertEquals(0, advantaged.awayGoals());
    }

    @Test
    void equalReducedLineupsHaveNoNumericalAdvantage() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var homeDismissal = engine.advanceWithCard(
                kickoff,
                Side.HOME,
                3L,
                EventType.RED_CARD);

        var bothDismissals = engine.advanceWithCard(
                homeDismissal,
                Side.AWAY,
                103L,
                EventType.RED_CARD);

        var normal = engine.advance(
                kickoff,
                1,
                scriptedRandom(0.07, 0.10));

        var reduced = engine.advance(
                bothDismissals,
                1,
                scriptedRandom(0.07, 0.10));

        assertEquals(10, reduced.home().starters().size());
        assertEquals(10, reduced.away().starters().size());

        assertEquals(normal.homeGoals(), reduced.homeGoals());
        assertEquals(normal.awayGoals(), reduced.awayGoals());
    }

    @Test
    void numericalDisadvantageReducesOffensiveOpportunities() {

        var kickoff = engine.start(
                lineup(0, 75),
                lineup(100, 75));

        var reduced = engine.advanceWithCard(
                kickoff,
                Side.HOME,
                3L,
                EventType.RED_CARD);

        int normalHomeGoals = 0;
        int normalAwayGoals = 0;

        int reducedHomeGoals = 0;
        int reducedAwayGoals = 0;

        int simulations = 10_000;

        for (int i = 0; i < simulations; i++) {

            double initiative = (i + 0.5) / simulations;

            var normalResult = engine.advance(
                    kickoff,
                    1,
                    scriptedRandom(initiative, 0.10));

            var reducedResult = engine.advance(
                    reduced,
                    1,
                    scriptedRandom(initiative, 0.10));

            normalHomeGoals += normalResult.homeGoals();
            normalAwayGoals += normalResult.awayGoals();

            reducedHomeGoals += reducedResult.homeGoals();
            reducedAwayGoals += reducedResult.awayGoals();
        }

        assertTrue(
                reducedHomeGoals < normalHomeGoals * 0.85,
                "L'équipe en infériorité doit attaquer moins souvent.");

        assertTrue(
                reducedAwayGoals > normalAwayGoals * 1.20,
                "L'équipe en supériorité doit attaquer davantage.");
    }

    @Test
    void disciplinaryEventsRemainBalancedAcrossCompleteMatches() {

        int simulations = 3000;

        long yellowCards = 0;
        long secondYellowCards = 0;
        long directRedCards = 0;

        long matchesWithDismissal = 0;

        long homeGoals = 0;
        long awayGoals = 0;

        var random = new Random(2026);

        for (int i = 0; i < simulations; i++) {

            var kickoff = engine.start(
                    lineup(0, 75),
                    lineup(100, 75),
                    96);

            var result = engine.advance(
                    kickoff,
                    96,
                    random);

            assertTrue(result.finished());

            homeGoals += result.homeGoals();
            awayGoals += result.awayGoals();

            boolean hasDismissal = false;

            for (var event : result.events()) {

                switch (event.type()) {

                    case YELLOW_CARD -> yellowCards++;

                    case SECOND_YELLOW_CARD -> {
                        yellowCards++;
                        secondYellowCards++;
                        hasDismissal = true;
                    }

                    case RED_CARD -> {
                        directRedCards++;
                        hasDismissal = true;
                    }

                    default -> {
                        // Aucun événement disciplinaire.
                    }
                }
            }

            if (hasDismissal) {
                matchesWithDismissal++;
            }
        }

        double averageYellows = (double) yellowCards / simulations;

        double averageSecondYellows = (double) secondYellowCards / simulations;

        double averageDirectReds = (double) directRedCards / simulations;

        double averageDismissals = averageSecondYellows + averageDirectReds;

        double dismissalMatchPercentage = 100.0 * matchesWithDismissal / simulations;

        double averageHomeGoals = (double) homeGoals / simulations;

        double averageAwayGoals = (double) awayGoals / simulations;

        System.getLogger(LiveMatchEngineTest.class.getName())
                .log(
                        System.Logger.Level.INFO,
                        String.format(
                                java.util.Locale.ROOT,
                                """

                                        ===== EQUILIBRAGE DU MOTEUR COACH =====
                                        Matchs simules : %d
                                        Jaunes par match : %.3f
                                        Deuxiemes jaunes par match : %.3f
                                        Rouges directs par match : %.3f
                                        Expulsions par match : %.3f
                                        Matchs avec expulsion : %.2f %%
                                        Buts domicile par match : %.3f
                                        Buts exterieur par match : %.3f
                                        Buts totaux par match : %.3f
                                        ======================================
                                        """,
                                simulations,
                                averageYellows,
                                averageSecondYellows,
                                averageDirectReds,
                                averageDismissals,
                                dismissalMatchPercentage,
                                averageHomeGoals,
                                averageAwayGoals,
                                averageHomeGoals + averageAwayGoals));

        assertTrue(
                averageYellows >= 3.9
                        && averageYellows <= 5.0,
                "Le nombre moyen de cartons jaunes est desequilibre.");

        assertTrue(
                averageDirectReds >= 0.13
                        && averageDirectReds <= 0.25,
                "Le nombre moyen de rouges directs est desequilibre.");

        assertTrue(
                averageSecondYellows >= 0.15
                        && averageSecondYellows <= 0.55,
                "Le nombre moyen de deuxiemes jaunes est desequilibre.");
    }
}
