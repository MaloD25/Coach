package com.malo.coach.calendar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Simule le match du joueur, sans dépendre du calendrier ni de la base. */
final class LiveMatchEngine {

    private static final int REGULATION_END = 90;
    private static final int MIN_MATCH_END = 93;
    private static final int MAX_MATCH_END = 99;
    private static final int MAX_SUBSTITUTIONS = 5;
    private static final int EMERGENCY_KEEPER_PENALTY = 55;

    private static final double BASE_SHOT_CHANCE = 0.071;
    private static final double HOME_ADVANTAGE = 0.004;
    private static final double NON_GOAL_SAVE_RATE = 0.30;

    State start(Lineup home, Lineup away) {
        // Compatibilité avec les tests et anciennes utilisations.
        return start(home, away, REGULATION_END);
    }

    State start(Lineup home, Lineup away, Integer endMinute) {
        if (endMinute != REGULATION_END
                && (endMinute < MIN_MATCH_END
                        || endMinute > MAX_MATCH_END)) {
            throw new IllegalArgumentException(
                    "La fin du match doit être entre 93 et 99 minutes.");
        }

        return new State(
                0, home, away, List.of(), endMinute);
    }

    State advance(State state, int minutes, RandomGenerator random) {
        if (minutes < 1) {
            throw new IllegalArgumentException("L'avance doit être d'au moins une minute.");
        }
        Objects.requireNonNull(random, "Le générateur aléatoire est obligatoire.");
        if (state.finished()) {
            return state;
        }

        int target = state.minute() + Math.min(
                minutes,
                state.endMinute() - state.minute());
        List<Event> events = new ArrayList<>(state.events());

        double homeChance = chanceToShoot(
                state.home(), state.away(), true);

        double awayChance = chanceToShoot(
                state.away(), state.home(), false);

        for (int minute = state.minute() + 1; minute <= target; minute++) {
            double initiative = random.nextDouble();
            if (initiative < homeChance) {
                events.add(resolveShot(minute, Side.HOME, state.home(), state.away(), random));
            } else if (initiative < homeChance + awayChance) {
                events.add(resolveShot(minute, Side.AWAY, state.away(), state.home(), random));
            }
        }

        return new State(
                target,
                state.home(),
                state.away(),
                events,
                state.endMinute());
    }

    State substitute(
            State state,
            Side side,
            long outgoingId,
            long incomingId) {

        // Conserver le comportement actuel pour les
        // anciennes utilisations du moteur.
        return substitute(
                state, side, outgoingId, incomingId, null);
    }

    State substitute(
            State state,
            Side side,
            long outgoingId,
            long incomingId,
            Player effectiveIncoming) {

        Objects.requireNonNull(
                side,
                "Le côté du remplacement est obligatoire.");

        if (state.finished()) {
            throw new IllegalStateException(
                    "Le match est terminé.");
        }

        if (state.substitutionsRemaining(side) == 0) {
            throw new IllegalArgumentException(
                    "Les cinq remplacements de cette équipe ont déjà été utilisés.");
        }

        Lineup current = side == Side.HOME
                ? state.home()
                : state.away();

        Lineup updated = current.replace(
                outgoingId,
                incomingId,
                effectiveIncoming);

        List<Event> events = new ArrayList<>(state.events());

        events.add(new Event(
                state.minute(),
                side,
                EventType.SUBSTITUTION,
                outgoingId,
                incomingId));

        return new State(
                state.minute(),
                side == Side.HOME ? updated : state.home(),
                side == Side.AWAY ? updated : state.away(),
                events,
                state.endMinute());

    }

    private double chanceToShoot(
            Lineup attacking,
            Lineup defending,
            boolean atHome) {

        double attack = averageRating(attacking.attackers());

        double defence = averageRating(
                defending.starters().stream()
                        .filter(player -> player.role() == Role.DEFENDER
                                || player.id() == defending.goalkeeperId())
                        .toList());

        double homeAdjustment = atHome ? HOME_ADVANTAGE : -HOME_ADVANTAGE;

        return Math.clamp(
                BASE_SHOT_CHANCE
                        + homeAdjustment
                        + (attack - defence) * 0.0012,
                0.035,
                0.16);
    }

    static Player selectShooter(
            List<Player> attackers,
            RandomGenerator random) {

        Objects.requireNonNull(attackers);
        Objects.requireNonNull(random);

        if (attackers.isEmpty()) {
            throw new IllegalArgumentException(
                    "Aucun tireur disponible.");
        }

        int totalWeight = attackers.stream()
                .mapToInt(LiveMatchEngine::shooterWeight)
                .sum();

        int draw = random.nextInt(totalWeight);

        for (Player attacker : attackers) {

            draw -= shooterWeight(attacker);

            if (draw < 0) {
                return attacker;
            }
        }

        throw new IllegalStateException(
                "Impossible de sélectionner un tireur.");
    }

    private static int shooterWeight(Player player) {

        int roleWeight = switch (player.role()) {
            case FORWARD -> 6;
            case MIDFIELDER -> 3;
            case DEFENDER -> 1;
            case GOALKEEPER -> 1;
        };

        int ratingFactor = player.rating() + 20;

        return roleWeight * ratingFactor * ratingFactor;
    }

    private Event resolveShot(
            int minute, Side side, Lineup attacking, Lineup defending, RandomGenerator random) {
        List<Player> attackers = attacking.attackers();
        Player shooter = selectShooter(attackers, random);
        Player goalkeeper = defending.goalkeeper();
        int keeperRating = goalkeeper.role() == Role.GOALKEEPER
                ? goalkeeper.rating()
                : Math.max(0, goalkeeper.rating() - EMERGENCY_KEEPER_PENALTY);

        double chanceToScore = Math.clamp(
                0.20 + (shooter.rating() - keeperRating) * 0.004, 0.06, 0.58);
        double outcome = random.nextDouble();

        if (outcome < chanceToScore) {
            return new Event(minute, side, EventType.GOAL, shooter.id(), null);
        }

        double saveThreshold = chanceToScore
                + (1.0 - chanceToScore) * NON_GOAL_SAVE_RATE;

        if (outcome < saveThreshold) {
            return new Event(
                    minute,
                    side.opposite(),
                    EventType.SAVE,
                    goalkeeper.id(),
                    null);
        }

        return new Event(minute, side, EventType.SHOT, shooter.id(), null);
    }

    private static double averageRating(List<Player> players) {
        return players.stream().mapToInt(Player::rating).average().orElseThrow();
    }

    enum Side {
        HOME,
        AWAY;

        private Side opposite() {
            return this == HOME ? AWAY : HOME;
        }
    }

    enum Role {
        GOALKEEPER, DEFENDER, MIDFIELDER, FORWARD
    }

    enum EventType {
        GOAL, SAVE, SHOT, SUBSTITUTION
    }

    record Player(long id, Role role, int rating) {
        Player {
            Objects.requireNonNull(role, "Le poste est obligatoire.");
            if (id <= 0 || rating < 0 || rating > 100) {
                throw new IllegalArgumentException("Identifiant ou note de joueur invalide.");
            }
        }
    }

    record Lineup(List<Player> starters, List<Player> bench, Long goalkeeperId) {
        Lineup(List<Player> starters, List<Player> bench) {
            this(starters, bench, null);
        }

        Lineup {
            starters = List.copyOf(starters);
            bench = List.copyOf(bench);

            if (starters.size() != 11) {
                throw new IllegalArgumentException("Le onze doit contenir 11 joueurs.");
            }

            // Au coup d'envoi ou dans une ancienne sauvegarde sans goalkeeperId.
            if (goalkeeperId == null) {
                var naturalKeepers = starters.stream()
                        .filter(player -> player.role() == Role.GOALKEEPER)
                        .toList();
                if (naturalKeepers.size() != 1) {
                    throw new IllegalArgumentException("Il faut exactement un gardien au coup d'envoi.");
                }
                goalkeeperId = naturalKeepers.getFirst().id();
            } else {
                long assignedId = goalkeeperId;
                if (starters.stream().noneMatch(player -> player.id() == assignedId)) {
                    throw new IllegalArgumentException("Le gardien désigné doit être sur le terrain.");
                }
            }

            Set<Long> ids = new HashSet<>();
            starters.forEach(player -> ids.add(player.id()));
            bench.forEach(player -> ids.add(player.id()));
            if (ids.size() != starters.size() + bench.size()) {
                throw new IllegalArgumentException("Un joueur ne peut apparaître qu'une fois par équipe.");
            }
        }

        private Player goalkeeper() {
            return starters.stream()
                    .filter(player -> player.id() == goalkeeperId)
                    .findFirst()
                    .orElseThrow();
        }

        private List<Player> attackers() {
            List<Player> preferred = starters.stream()
                    .filter(player -> player.id() != goalkeeperId)
                    .filter(player -> player.role() == Role.FORWARD || player.role() == Role.MIDFIELDER)
                    .toList();

            return preferred.isEmpty()
                    ? starters.stream().filter(player -> player.id() != goalkeeperId).toList()
                    : preferred;
        }

        private Lineup replace(
                long outgoingId,
                long incomingId,
                Player effectiveIncoming) {

            // Le joueur doit réellement être sur le banc.
            Player incoming = bench.stream()
                    .filter(player -> player.id() == incomingId)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "L'entrant doit être sur le banc."));

            // Vérifier que la note effective correspond
            // bien au joueur que nous souhaitons faire entrer.
            if (effectiveIncoming != null
                    && effectiveIncoming.id() != incomingId) {

                throw new IllegalArgumentException(
                        "La note effective ne correspond pas au remplaçant.");
            }

            Player playerToInsert = effectiveIncoming != null
                    ? effectiveIncoming
                    : incoming;

            List<Player> updatedStarters = new ArrayList<>(starters);

            for (int index = 0; index < updatedStarters.size(); index++) {

                if (updatedStarters.get(index).id() == outgoingId) {

                    updatedStarters.set(index, playerToInsert);

                    List<Player> updatedBench = bench.stream()
                            .filter(player -> player.id() != incomingId)
                            .toList();

                    long nextGoalkeeperId = outgoingId == goalkeeperId
                            ? incomingId
                            : goalkeeperId;

                    return new Lineup(
                            updatedStarters,
                            updatedBench,
                            nextGoalkeeperId);
                }
            }

            throw new IllegalArgumentException(
                    "Le sortant doit être sur le terrain.");
        }
    }

    record Event(int minute, Side side, EventType type, long playerId, Long incomingPlayerId) {
    }

    record State(
            int minute,
            Lineup home,
            Lineup away,
            List<Event> events,
            int endMinute) {
        // Les anciens appels utilisent la fin réglementaire.
        State(
                int minute,
                Lineup home,
                Lineup away,
                List<Event> events) {
            this(minute, home, away, events, REGULATION_END);
        }

        State {
            if (minute < 0 || minute > endMinute) {
                throw new IllegalArgumentException("Minute de match invalide.");
            }
            Objects.requireNonNull(home, "L'équipe à domicile est obligatoire.");
            Objects.requireNonNull(away, "L'équipe à l'extérieur est obligatoire.");
            events = List.copyOf(events);
        }

        boolean finished() {
            return minute == endMinute;
        }

        int homeGoals() {
            return goalsFor(Side.HOME);
        }

        int awayGoals() {
            return goalsFor(Side.AWAY);
        }

        int substitutionsRemaining(Side side) {
            long used = events.stream()
                    .filter(event -> event.type() == EventType.SUBSTITUTION && event.side() == side)
                    .count();
            return (int) Math.max(0, MAX_SUBSTITUTIONS - used);
        }

        private int goalsFor(Side side) {
            return (int) events.stream()
                    .filter(event -> event.type() == EventType.GOAL && event.side() == side)
                    .count();
        }
    }
}
