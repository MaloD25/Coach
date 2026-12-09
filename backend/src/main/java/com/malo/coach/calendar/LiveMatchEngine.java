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
    private static final int STARTING_PLAYERS = 11;
    private static final int MIN_PLAYERS = 7;
    private static final int EMERGENCY_KEEPER_PENALTY = 55;

    private static final double BASE_SHOT_CHANCE = 0.071;
    private static final double HOME_ADVANTAGE = 0.004;
    private static final double NON_GOAL_SAVE_RATE = 0.30;
    private static final double YELLOW_CARD_CHANCE = 0.045;
    private static final double RED_CARD_CHANCE = 0.002;
    private static final double NUMERICAL_ADVANTAGE_FACTOR = 1.25;

    State start(Lineup home, Lineup away) {
        // Compatibilité avec les tests et anciennes utilisations.
        return start(home, away, REGULATION_END);
    }

    State start(Lineup home, Lineup away, Integer endMinute) {

        if (home.starters().size() != STARTING_PLAYERS
                || away.starters().size() != STARTING_PLAYERS) {

            throw new IllegalArgumentException(
                    "Chaque équipe doit commencer avec 11 joueurs.");
        }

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
        return advance(state, minutes, random, false);
    }

    State advance(State state, int minutes, RandomGenerator random, boolean neutralVenue) {

        if (minutes < 1) {
            throw new IllegalArgumentException(
                    "L'avance doit être d'au moins une minute.");
        }

        Objects.requireNonNull(
                random,
                "Le générateur aléatoire est obligatoire.");

        if (state.finished()) {
            return state;
        }

        int target = state.minute() + Math.min(
                minutes,
                state.endMinute() - state.minute());

        State current = state;

        while (current.minute() < target) {
            current = advanceOneMinute(current, random, neutralVenue);
        }

        return current;
    }

    private State advanceOneMinute(
            State state,
            RandomGenerator random, boolean neutralVenue) {

        int minute = state.minute() + 1;

        double homeChance = chanceToShoot(
                state.home(), state.away(), neutralVenue ? 0 : HOME_ADVANTAGE);

        double awayChance = chanceToShoot(
                state.away(), state.home(), neutralVenue ? 0 : -HOME_ADVANTAGE);

        double initiative = random.nextDouble();

        // Carton rouge direct.
        if (initiative >= 1.0 - RED_CARD_CHANCE) {

            return advanceDisciplinaryMinute(
                    state,
                    EventType.RED_CARD,
                    random);
        }

        // Carton jaune, éventuellement suivi d'une expulsion.
        if (initiative >= 1.0
                - RED_CARD_CHANCE
                - YELLOW_CARD_CHANCE) {

            return advanceDisciplinaryMinute(
                    state,
                    EventType.YELLOW_CARD,
                    random);
        }

        List<Event> events = new ArrayList<>(state.events());

        if (initiative < homeChance) {

            events.add(resolveShot(
                    minute,
                    Side.HOME,
                    state.home(),
                    state.away(),
                    random));

        } else if (initiative < homeChance + awayChance) {

            events.add(resolveShot(
                    minute,
                    Side.AWAY,
                    state.away(),
                    state.home(),
                    random));
        }

        return new State(
                minute,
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
        return substitute(state, side, outgoingId, incomingId, effectiveIncoming, false);
    }

    State bringOnGoalkeeper(State state, Side side, long outgoingId, Player goalkeeper) {
        var lineup = side == Side.HOME ? state.home() : state.away();
        if (lineup.goalkeeper().role() == Role.GOALKEEPER || goalkeeper.role() != Role.GOALKEEPER
                || lineup.bench().stream().noneMatch(player -> player.id() == goalkeeper.id()
                        && player.role() == Role.GOALKEEPER)) {
            throw new IllegalArgumentException("Un gardien de métier disponible doit remplacer le gardien de fortune.");
        }
        return substitute(state, side, outgoingId, goalkeeper.id(), goalkeeper, true);
    }

    private State substitute(
            State state,
            Side side,
            long outgoingId,
            long incomingId,
            Player effectiveIncoming,
            boolean designateIncomingKeeper) {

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
        if (designateIncomingKeeper) {
            updated = new Lineup(updated.starters(), updated.bench(), incomingId);
        }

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

    private State advanceDisciplinaryMinute(
            State state,
            EventType cardType,
            RandomGenerator random) {

        // Choisir l'équipe sanctionnée.
        Side side = random.nextInt(2) == 0
                ? Side.HOME
                : Side.AWAY;

        Lineup lineup = side == Side.HOME
                ? state.home()
                : state.away();

        List<Player> candidates = lineup.starters();

        // Protection provisoire : éviter de descendre sous
        // les sept joueurs autorisés par notre modèle.
        if (lineup.starters().size() == MIN_PLAYERS) {

            candidates = cardType == EventType.RED_CARD
                    ? List.of()
                    : candidates.stream()
                            .filter(player -> state.yellowCardsFor(
                                    side, player.id()) == 0)
                            .toList();
        }

        // Aucun joueur éligible à cette sanction.
        if (candidates.isEmpty()) {

            return new State(
                    state.minute() + 1,
                    state.home(),
                    state.away(),
                    state.events(),
                    state.endMinute());
        }

        Player player = candidates.get(
                random.nextInt(candidates.size()));

        return advanceWithCard(
                state,
                side,
                player.id(),
                cardType);
    }

    State advanceWithCard(
            State state,
            Side side,
            long playerId,
            EventType cardType) {

        Objects.requireNonNull(side);
        Objects.requireNonNull(cardType);

        if (state.finished()) {
            throw new IllegalStateException(
                    "Le match est terminé.");
        }

        if (cardType != EventType.YELLOW_CARD
                && cardType != EventType.RED_CARD) {

            throw new IllegalArgumentException(
                    "Le carton doit être jaune ou rouge.");
        }

        Lineup current = side == Side.HOME
                ? state.home()
                : state.away();

        boolean onPitch = current.starters().stream()
                .anyMatch(player -> player.id() == playerId);

        if (!onPitch || state.isDismissed(side, playerId)) {

            throw new IllegalArgumentException(
                    "Le joueur sanctionné doit être sur le terrain.");
        }

        EventType effectiveCard = cardType;

        // Un deuxième carton jaune provoque une expulsion.
        if (cardType == EventType.YELLOW_CARD
                && state.yellowCardsFor(side, playerId) >= 1) {

            effectiveCard = EventType.SECOND_YELLOW_CARD;
        }

        boolean dismissal = effectiveCard == EventType.RED_CARD
                || effectiveCard == EventType.SECOND_YELLOW_CARD;

        Lineup updated = dismissal
                ? current.dismiss(playerId)
                : current;

        int minute = state.minute() + 1;

        List<Event> events = new ArrayList<>(state.events());

        events.add(new Event(
                minute,
                side,
                effectiveCard,
                playerId,
                null));

        return new State(
                minute,
                side == Side.HOME ? updated : state.home(),
                side == Side.AWAY ? updated : state.away(),
                events,
                state.endMinute());
    }

    private double chanceToShoot(
            Lineup attacking,
            Lineup defending,
            double homeAdjustment) {

        double attack = averageRating(attacking.attackers());

        double defence = averageRating(
                defending.starters().stream()
                        .filter(player -> player.role() == Role.DEFENDER
                                || player.id() == defending.goalkeeperId())
                        .toList());

        double baseChance = Math.clamp(
                BASE_SHOT_CHANCE
                        + homeAdjustment
                        + (attack - defence) * 0.0012,
                0.035,
                0.16);

        // Différence du nombre de joueurs sur le terrain.
        int numericalDifference = attacking.starters().size()
                - defending.starters().size();

        // Appliquer l'avantage ou le désavantage numérique.
        double numericalFactor = Math.pow(
                NUMERICAL_ADVANTAGE_FACTOR,
                numericalDifference);

        return baseChance * numericalFactor;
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
        int keeperRating = goalkeeper.effectiveKeeperRating();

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
        GOAL,
        SAVE,
        SHOT,
        SUBSTITUTION,
        YELLOW_CARD,
        SECOND_YELLOW_CARD,
        RED_CARD
    }

    record Player(long id, Role role, int rating) {
        Player {
            Objects.requireNonNull(role, "Le poste est obligatoire.");
            if (id <= 0 || rating < 0 || rating > 100) {
                throw new IllegalArgumentException("Identifiant ou note de joueur invalide.");
            }
        }

        int effectiveKeeperRating() {
            return role == Role.GOALKEEPER ? rating : Math.max(0, rating - EMERGENCY_KEEPER_PENALTY);
        }
    }

    record Lineup(List<Player> starters, List<Player> bench, Long goalkeeperId) {
        Lineup(List<Player> starters, List<Player> bench) {
            this(starters, bench, null);
        }

        Lineup {
            starters = List.copyOf(starters);
            bench = List.copyOf(bench);

            if (starters.size() < MIN_PLAYERS
                    || starters.size() > STARTING_PLAYERS) {

                throw new IllegalArgumentException(
                        "Une équipe doit contenir entre 7 et 11 joueurs actifs.");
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

        Player goalkeeper() {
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

        Lineup dismiss(long playerId) {

            boolean onPitch = starters.stream()
                    .anyMatch(player -> player.id() == playerId);

            if (!onPitch) {
                throw new IllegalArgumentException(
                        "Le joueur expulsé doit être sur le terrain.");
            }

            if (starters.size() <= MIN_PLAYERS) {
                throw new IllegalStateException(
                        "L'équipe ne peut pas poursuivre avec moins de 7 joueurs.");
            }

            List<Player> remainingStarters = starters.stream()
                    .filter(player -> player.id() != playerId)
                    .toList();

            long nextGoalkeeperId = goalkeeperId;

            // Si le gardien est expulsé, désigner un nouveau gardien.
            if (playerId == goalkeeperId) {

                Player replacementKeeper = remainingStarters.stream()
                        .max(java.util.Comparator
                                .comparing((Player player) -> player.role() == Role.GOALKEEPER)
                                .thenComparingInt(Player::rating))
                        .orElseThrow();

                nextGoalkeeperId = replacementKeeper.id();
            }

            return new Lineup(
                    remainingStarters,
                    bench,
                    nextGoalkeeperId);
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

        int yellowCardsFor(Side side, long playerId) {

            return (int) events.stream()
                    .filter(event -> event.side() == side)
                    .filter(event -> event.playerId() == playerId)
                    .filter(event -> event.type() == EventType.YELLOW_CARD
                            || event.type() == EventType.SECOND_YELLOW_CARD)
                    .count();
        }

        boolean isDismissed(Side side, long playerId) {

            return events.stream()
                    .filter(event -> event.side() == side)
                    .filter(event -> event.playerId() == playerId)
                    .anyMatch(event -> event.type() == EventType.RED_CARD
                            || event.type() == EventType.SECOND_YELLOW_CARD);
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
