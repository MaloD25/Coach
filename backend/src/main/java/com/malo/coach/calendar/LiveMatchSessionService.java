package com.malo.coach.calendar;

import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;
import java.util.Map;
import java.util.HashMap;
import java.util.random.RandomGenerator;

import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.SquadPlayerResponse;
import com.malo.coach.club.LineupFormation;
import com.malo.coach.club.ClubMatchConfigurationService;
import com.malo.coach.club.TacticCode;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;

@Service
public class LiveMatchSessionService {

        private static final int REGULATION_END = 90;
        private static final int MIN_MATCH_END = 93;
        private static final int MAX_MATCH_END = 99;
        private static final long MINUTE_SEED_STEP = 0x9E3779B97F4A7C15L;

        private final ClubRepository clubs;
        private final CareerCalendarRepository calendar;
        private final LiveMatchSetupService setup;
        private final JdbcTemplate jdbc;
        private final ObjectMapper json;
        private final LiveMatchEngine engine = new LiveMatchEngine();
        private final OpponentSubstitutions opponentSubstitutions = new OpponentSubstitutions();
        private final RandomGenerator shootoutRandom = new SecureRandom();
        private final CareerMatchSimulationService results;
        private final ClubMatchConfigurationService configuration;
        private final SportingSeasonProgressService sportingProgress;

        public LiveMatchSessionService(
                        ClubRepository clubs,
                        CareerCalendarRepository calendar,
                        LiveMatchSetupService setup,
                        ClubMatchConfigurationService configuration,
                        CareerMatchSimulationService results,
                        JdbcTemplate jdbc,
                        ObjectMapper json, SportingSeasonProgressService sportingProgress) {

                this.clubs = clubs;
                this.calendar = calendar;
                this.setup = setup;
                this.configuration = configuration;
                this.results = results;
                this.jdbc = jdbc;
                this.json = json;
                this.sportingProgress = sportingProgress;
        }

        @Transactional
        public Kickoff start(String ownerEmail, long matchId) {
                var fixture = lockClubAndFindFixture(ownerEmail, matchId);

                var existing = findKickoff(matchId);
                if (existing.isPresent()) {
                        var saved = existing.orElseThrow();
                        return new Kickoff(saved.fixture().withOpponentLogo(fixture.opponentClubLogoId()),
                                        saved.home(), saved.away(), saved.minute(), saved.homeGoals(),
                                        saved.awayGoals(), saved.tacticCode(), saved.endMinute());
                }

                if (fixture.homeGoals() != null) {
                        throw new CareerMatchSimulationService.MatchNotPlayableException();
                }

                if (fixture.sportingFormat().full()) {
                        sportingProgress.requirePlayerMatch(fixture.careerClubId(), fixture.seasonId(), matchId);
                }
                var ready = setup.prepare(ownerEmail, matchId, fixture);

                // Récupérer la tactique enregistrée pour le club.
                TacticCode tacticCode = configuration
                                .getConfiguration(ownerEmail)
                                .tacticCode();

                // Figer la tactique dans la session du match.
                Kickoff kickoff = Kickoff.from(ready, tacticCode);

                jdbc.update("""
                                INSERT INTO career_live_match_sessions (fixture_id, kickoff)
                                VALUES (?, CAST(? AS jsonb))
                                """, matchId, json.writeValueAsString(kickoff));

                return kickoff;
        }

        @Transactional
        public LiveProgress getProgress(String ownerEmail, long matchId) {
                var fixture = lockClubAndFindFixture(ownerEmail, matchId);

                return loadProgress(matchId)
                                .map(saved -> toLiveProgress(withShootout(saved, fixture, matchId), fixture))
                                .orElseThrow(SessionNotStartedException::new);
        }

        @Transactional
        public LiveProgress advance(String ownerEmail, long matchId, int targetMinute) {

                var fixture = requireUnplayedFixture(ownerEmail, matchId);
                var rules = results.liveRules(fixture, matchId);
                int maxMinute = MAX_MATCH_END + (rules != null && rules.decisive() ? EuropeanMatchRules.EXTRA_TIME_MINUTES : 0);
                if (targetMinute < 1 || targetMinute > maxMinute) {
                        throw new InvalidTargetMinuteException();
                }

                Progress saved = loadProgress(matchId).orElseThrow(SessionNotStartedException::new);
                var state = saved.state();

                if (state.finished() || targetMinute <= state.minute()) {
                        return toLiveProgress(withShootout(saved, fixture, matchId), fixture);
                }

                var kickoff = findKickoff(matchId).orElseThrow(SessionNotStartedException::new);
                int regulationEnd = kickoff.endMinute();
                var opponent = fixture.playerAtHome() ? LiveMatchEngine.Side.AWAY : LiveMatchEngine.Side.HOME;
                for (int minute = state.minute() + 1; minute <= targetMinute && !state.finished(); minute++) {
                        // La même minute utilise le même tirage, quelle que soit la vitesse choisie.
                        long minuteSeed = saved.seed() ^ (MINUTE_SEED_STEP * minute);
                        state = engine.advance(state, 1, new SplittableRandom(minuteSeed), rules != null && rules.neutral());
                        if (state.finished() && rules != null && rules.decisive()) {
                                if (state.minute() == regulationEnd && rules.tied(rules.regulation(state, regulationEnd))) {
                                        state = new LiveMatchEngine.State(state.minute(), state.home(), state.away(),
                                                        state.events(), regulationEnd + EuropeanMatchRules.EXTRA_TIME_MINUTES);
                                }
                        }
                        int homeLead = state.homeGoals() - state.awayGoals();
                        if (rules != null) homeLead += rules.previousHome() - rules.previousAway();
                        state = opponentSubstitutions.apply(engine, state, kickoff.opponent(), opponent, regulationEnd,
                                        fixture.playerAtHome() ? -homeLead : homeLead,
                                        new SplittableRandom(Long.rotateLeft(minuteSeed, 29)));
                }

                var updated = withShootout(new Progress(saved.seed(), state, null), fixture, matchId);
                saveProgress(matchId, updated);

                return toLiveProgress(updated, fixture);
        }

        @Transactional
        public LiveProgress playKick(String ownerEmail, long matchId, int index, InteractiveShootout.Direction direction) {
                var fixture = lockClubAndFindFixture(ownerEmail, matchId);
                var progress = withShootout(loadProgress(matchId).orElseThrow(SessionNotStartedException::new),
                                fixture, matchId);
                if (progress.shootout() == null || fixture.homeGoals() != null
                                && index >= progress.shootout().kicks().size()) {
                        throw new CareerMatchSimulationService.MatchNotPlayableException("Aucune séance de tirs au but disponible.");
                }
                var shootout = progress.shootout().submit(index, fixture.playerAtHome(), direction, shootoutRandom);
                if (shootout == progress.shootout()) return toLiveProgress(progress, fixture);
                var updated = new Progress(progress.seed(), progress.state(), shootout);
                saveProgress(matchId, updated);
                return toLiveProgress(updated, fixture);
        }

        private Progress withShootout(Progress progress, CareerCalendarRepository.PlayableFixture fixture, long matchId) {
                if (fixture.homeGoals() != null || progress.shootout() != null
                                || !results.requiresShootout(fixture, matchId, progress.state())) return progress;
                var state = progress.state();
                return new Progress(progress.seed(), state, InteractiveShootout.start(state.home(), state.away()));
        }

        @Transactional
        public LiveProgress substitute(
                        String ownerEmail, long matchId, int expectedMinute, long outgoingId, long incomingId) {
                if (expectedMinute < 0 || expectedMinute > MAX_MATCH_END + EuropeanMatchRules.EXTRA_TIME_MINUTES
                                || outgoingId < 1 || incomingId < 1 || outgoingId == incomingId) {
                        throw new InvalidSubstitutionException(
                                        "La minute ou les joueurs du remplacement sont invalides.");
                }

                var fixture = requireUnplayedFixture(ownerEmail, matchId);
                if (expectedMinute > MAX_MATCH_END && !fixture.fullNationalCup()
                                && !ChampionsLeagueCalendarRepository.isEuropean(fixture.competitionCode())) {
                        throw new InvalidSubstitutionException("La minute ou les joueurs du remplacement sont invalides.");
                }

                Kickoff kickoff = findKickoff(matchId).orElseThrow(SessionNotStartedException::new);
                Progress saved = loadProgress(matchId).orElseThrow(SessionNotStartedException::new);
                var state = saved.state();

                var side = kickoff.fixture().playerAtHome()
                                ? LiveMatchEngine.Side.HOME
                                : LiveMatchEngine.Side.AWAY;

                boolean alreadyApplied = state.events().stream()
                                .anyMatch(event -> event.type() == LiveMatchEngine.EventType.SUBSTITUTION
                                                && event.side() == side
                                                && event.minute() == expectedMinute
                                                && event.playerId() == outgoingId
                                                && event.incomingPlayerId() != null
                                                && event.incomingPlayerId() == incomingId);

                if (alreadyApplied) {
                        return toLiveProgress(saved, fixture);
                }

                if (state.finished() || state.minute() != expectedMinute) {
                        throw new SubstitutionConflictException(state.finished()
                                        ? "Le match est terminé."
                                        : "La minute du match a changé. Recharge l'état du match.");
                }

                LiveMatchEngine.State updated;

                try {
                        // Identifier l'équipe concernée par le remplacement.
                        Team team = side == LiveMatchEngine.Side.HOME
                                        ? kickoff.home()
                                        : kickoff.away();

                        updated = replacePlayer(engine, team, state, side, outgoingId, incomingId);

                } catch (IllegalArgumentException exception) {
                        throw new InvalidSubstitutionException(
                                        exception.getMessage());
                }

                var progress = new Progress(saved.seed(), updated, null);
                saveProgress(matchId, progress);
                return toLiveProgress(progress, fixture);
        }

        private void saveProgress(long matchId, Progress progress) {
                jdbc.update("""
                                UPDATE career_live_match_sessions
                                SET progress = CAST(? AS jsonb)
                                WHERE fixture_id = ?
                                """, json.writeValueAsString(progress), matchId);
        }

        private CareerCalendarRepository.PlayableFixture requireUnplayedFixture(String ownerEmail, long matchId) {
                var fixture = lockClubAndFindFixture(ownerEmail, matchId);
                if (fixture.homeGoals() != null) {
                        throw new CareerMatchSimulationService.MatchNotPlayableException();
                }
                return fixture;
        }

        @Transactional
        public CareerMatchSimulationService.MatchResult finish(
                        String ownerEmail,
                        long matchId) {

                var fixture = lockClubAndFindFixture(ownerEmail, matchId);
                var saved = loadProgress(matchId)
                                .orElseThrow(SessionNotStartedException::new);
                var kickoff = findKickoff(matchId).orElseThrow(SessionNotStartedException::new);
                var shootout = withShootout(saved, fixture, matchId).shootout();
                if (fixture.homeGoals() == null && shootout != null && !shootout.complete()) {
                        throw new CareerMatchSimulationService.MatchNotPlayableException("La séance de tirs au but n’est pas terminée.");
                }
                return results.saveLiveResult(ownerEmail, matchId, kickoff, saved.state(),
                                shootout == null ? null : shootout.score());
        }

        private CareerCalendarRepository.PlayableFixture lockClubAndFindFixture(
                        String ownerEmail, long matchId) {
                var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                                .orElseThrow(CareerMatchSimulationService.MatchNotFoundException::new);

                return calendar.findPlayablePlayerFixture(club.getId(), matchId)
                                .orElseThrow(CareerMatchSimulationService.MatchNotFoundException::new);
        }

        private Optional<Kickoff> findKickoff(long matchId) {
                return jdbc.query("""
                                SELECT kickoff::text
                                FROM career_live_match_sessions
                                WHERE fixture_id = ?
                                """, (row, index) -> json.readValue(row.getString(1), Kickoff.class), matchId)
                                .stream()
                                .findFirst();
        }

        private Optional<Progress> loadProgress(long matchId) {
                return jdbc.query("""
                                SELECT kickoff::text, progress::text
                                FROM career_live_match_sessions
                                WHERE fixture_id = ?
                                """, (row, index) -> {
                        String progress = row.getString(2);

                        if (progress != null) {
                                return json.readValue(progress, Progress.class);
                        }

                        var kickoff = json.readValue(row.getString(1), Kickoff.class);

                        var state = engine.start(
                                        toLineup(kickoff.home()),
                                        toLineup(kickoff.away()),
                                        kickoff.endMinute());

                        return new Progress(ThreadLocalRandom.current().nextLong(), state, null);
                }, matchId).stream().findFirst();
        }

        static LiveMatchEngine.State replacePlayer(LiveMatchEngine engine, Team team, LiveMatchEngine.State state,
                        LiveMatchEngine.Side side, long outgoingId, long incomingId) {
                var effectiveIncoming = effectiveIncomingFor(team, state, side, outgoingId, incomingId);
                return engine.substitute(state, side, outgoingId, incomingId, effectiveIncoming);
        }

        static LiveMatchEngine.Player effectiveIncomingFor(
                        Team team,
                        LiveMatchEngine.State state,
                        LiveMatchEngine.Side side,
                        long outgoingId,
                        long incomingId) {

                // Anciennes sessions : conserver l'ancien comportement.
                if (team.assignedPositions() == null) {
                        return null;
                }

                var lineup = side == LiveMatchEngine.Side.HOME
                                ? state.home()
                                : state.away();

                var positionsByPlayer = activePositions(team, state, side);

                String assignedPosition = positionsByPlayer.get(outgoingId);

                if (assignedPosition == null) {
                        throw new IllegalArgumentException(
                                        "Le joueur sortant n'est pas sur le terrain.");
                }

                var incoming = team.squad().stream()
                                .filter(player -> player.id() == incomingId)
                                .findFirst()
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Le remplaçant est introuvable."));

                // Prendre en compte le gardien actuellement désigné,
                // y compris après une expulsion.
                if (outgoingId == lineup.goalkeeperId()) {

                        if (!"G".equals(incoming.position())) {
                                return null;
                        }

                        return LiveMatchSetupService.toEnginePlayer(
                                        incoming,
                                        "G");
                }

                return LiveMatchSetupService.toEnginePlayer(
                                incoming,
                                assignedPosition);
        }

        static Map<Long, String> activePositions(
                        Team team,
                        LiveMatchEngine.State state,
                        LiveMatchEngine.Side side) {

                Map<Long, String> positions = new HashMap<>();
                var initialPositions = team.assignedPositions() == null
                                ? team.starterIds().stream().map(id -> team.squad().stream()
                                                .filter(player -> player.id() == id).findFirst().orElseThrow().position())
                                                .toList()
                                : team.assignedPositions();

                if (team.starterIds().size() != initialPositions.size()) {

                        throw new IllegalStateException(
                                        "La formation initiale est incohérente.");
                }

                // Reconstituer la formation au coup d'envoi.
                for (int index = 0; index < team.starterIds().size(); index++) {

                        positions.put(
                                        team.starterIds().get(index),
                                                        initialPositions.get(index));
                }

                // Rejouer les événements dans leur ordre chronologique.
                for (var event : state.events()) {

                        if (event.side() != side) {
                                continue;
                        }

                        switch (event.type()) {

                                case SUBSTITUTION -> {

                                        String position = positions.remove(
                                                        event.playerId());

                                        if (position == null
                                                        || event.incomingPlayerId() == null) {

                                                throw new IllegalStateException(
                                                                "Historique des remplacements incohérent.");
                                        }

                                        positions.put(
                                                        event.incomingPlayerId(),
                                                        position);
                                }

                                case RED_CARD, SECOND_YELLOW_CARD ->
                                        positions.remove(event.playerId());

                                default -> {
                                        // Les autres événements ne changent pas la formation.
                                }
                        }
                }

                var lineup = side == LiveMatchEngine.Side.HOME
                                ? state.home()
                                : state.away();

                // Vérifier la cohérence avec les joueurs actifs du moteur.
                if (positions.size() != lineup.starters().size()
                                || lineup.starters().stream()
                                                .anyMatch(player -> !positions.containsKey(player.id()))) {

                        throw new IllegalStateException(
                                        "Les postes actifs sont incohérents.");
                }

                // Le gardien désigné peut avoir changé après une expulsion.
                positions.put(lineup.goalkeeperId(), "G");

                return positions;
        }

        static LiveMatchEngine.Lineup toLineup(Team team) {

                var players = team.squad().stream()
                                .map(LiveMatchSetupService::toEnginePlayer)
                                .toList();

                List<LiveMatchEngine.Player> starters;

                if (team.effectiveStarters() != null) {

                        // Nouvelles sessions : restaurer les notes
                        // et rôles effectifs du coup d'envoi.
                        starters = team.effectiveStarters();

                        if (starters.size() != team.starterIds().size()) {
                                throw new IllegalStateException(
                                                "La composition sauvegardée est incohérente.");
                        }

                        for (int index = 0; index < starters.size(); index++) {
                                if (starters.get(index).id() != team.starterIds().get(index)) {
                                        throw new IllegalStateException(
                                                        "Les titulaires sauvegardés ne correspondent pas.");
                                }
                        }

                } else {

                        // Compatibilité avec les anciennes sessions
                        // qui ne stockaient que les identifiants.
                        starters = team.starterIds().stream()
                                        .map(id -> players.stream()
                                                        .filter(player -> player.id() == id)
                                                        .findFirst()
                                                        .orElseThrow())
                                        .toList();
                }

                var bench = players.stream()
                                .filter(player -> !team.starterIds().contains(player.id()))
                                .toList();

                return new LiveMatchEngine.Lineup(starters, bench);
        }

        private static LiveProgress toLiveProgress(Progress progress, CareerCalendarRepository.PlayableFixture fixture) {
                var state = progress.state();
                var shootout = progress.shootout() == null ? null : progress.shootout().view(fixture.playerAtHome());
                var phase = phase(state, fixture, shootout);
                var events = state.events().stream()
                                .map(event -> new LiveEvent(
                                                event.minute(),
                                                event.side().name(),
                                                event.type().name(),
                                                event.playerId(),
                                                event.incomingPlayerId()))
                                .toList();

                return new LiveProgress(
                                state.minute(), state.homeGoals(), state.awayGoals(),
                                state.finished() && phase != Phase.SHOOTOUT, events,
                                LineupView.from(state.home(), state.substitutionsRemaining(LiveMatchEngine.Side.HOME)),
                                LineupView.from(state.away(), state.substitutionsRemaining(LiveMatchEngine.Side.AWAY)),
                                state.endMinute(), phase, shootout);
        }

        private static Phase phase(LiveMatchEngine.State state, CareerCalendarRepository.PlayableFixture fixture,
                        InteractiveShootout.View shootout) {
                if (fixture.homeGoals() != null) return Phase.OFFICIAL;
                if (!state.finished()) return Phase.PLAYING;
                if (shootout != null && shootout.nextKick() != null) return Phase.SHOOTOUT;
                return Phase.READY_TO_FINISH;
        }

        record Progress(long seed, LiveMatchEngine.State state, InteractiveShootout.Session shootout) {
        }

        public record Kickoff(
                        CareerMatch fixture,
                        Team home,
                        Team away,
                        int minute,
                        int homeGoals,
                        int awayGoals,
                        TacticCode tacticCode,
                        Integer endMinute) {

                // Validation et compatibilité avec les anciennes sessions JSON.
                public Kickoff {

                        // Anciennes sessions sans tactique sauvegardée.
                        if (tacticCode == null) {
                                tacticCode = TacticCode.BALANCED;
                        }

                        // Anciennes sessions sans temps additionnel.

                        if (endMinute == null || endMinute == 0) {
                                endMinute = REGULATION_END;
                        }

                        // Validation de la minute de fin.
                        if (endMinute != REGULATION_END
                                        && (endMinute < MIN_MATCH_END
                                                        || endMinute > MAX_MATCH_END)) {

                                throw new IllegalArgumentException(
                                                "Minute de fin du match invalide.");
                        }
                }

                // Compatibilité avec les anciens appels Java sans tactique.
                public Kickoff(
                                CareerMatch fixture,
                                Team home,
                                Team away,
                                int minute,
                                int homeGoals,
                                int awayGoals) {

                        this(
                                        fixture,
                                        home,
                                        away,
                                        minute,
                                        homeGoals,
                                        awayGoals,
                                        TacticCode.BALANCED,
                                        REGULATION_END);
                }

                // Compatibilité avec les appels possédant une tactique.
                public Kickoff(
                                CareerMatch fixture,
                                Team home,
                                Team away,
                                int minute,
                                int homeGoals,
                                int awayGoals,
                                TacticCode tacticCode) {

                        this(
                                        fixture,
                                        home,
                                        away,
                                        minute,
                                        homeGoals,
                                        awayGoals,
                                        tacticCode,
                                        REGULATION_END);
                }

                // Compatibilité avec les tests utilisant une minute de fin.
                public Kickoff(
                                CareerMatch fixture,
                                Team home,
                                Team away,
                                int minute,
                                int homeGoals,
                                int awayGoals,
                                int endMinute) {

                        this(
                                        fixture,
                                        home,
                                        away,
                                        minute,
                                        homeGoals,
                                        awayGoals,
                                        TacticCode.BALANCED,
                                        endMinute);
                }

                Team opponent() {
                        return fixture.playerAtHome() ? away : home;
                }

                private static Kickoff from(
                                LiveMatchSetupService.Setup ready,
                                TacticCode tacticCode) {

                        var state = ready.state();

                        // Le club du joueur utilise sa formation sauvegardée.
                        // L'IA utilise actuellement la formation 4-3-3.
                        List<String> homePositions = ready.fixture().playerAtHome()
                                        ? ready.playerAssignedPositions()
                                        : LineupFormation.POSITIONS;

                        List<String> awayPositions = ready.fixture().playerAtHome()
                                        ? LineupFormation.POSITIONS
                                        : ready.playerAssignedPositions();

                        // Entre 3 et 9 minutes additionnelles incluses.
                        int endMinute = REGULATION_END
                                        + ThreadLocalRandom.current().nextInt(3, 10);

                        return new Kickoff(
                                        ready.fixture(),
                                        Team.from(
                                                        ready.homeSquad(),
                                                        state.home(),
                                                        homePositions,
                                                        ready.fixture().playerAtHome() ? Map.of() : ready.opponentIdentities()),
                                        Team.from(
                                                        ready.awaySquad(),
                                                        state.away(),
                                                        awayPositions,
                                                        ready.fixture().playerAtHome() ? ready.opponentIdentities() : Map.of()),
                                        state.minute(),
                                        state.homeGoals(),
                                        state.awayGoals(),
                                        tacticCode,
                                        endMinute);
                }
        }

        public record Team(
                        List<SquadPlayerResponse> squad,
                        List<Long> starterIds,
                        List<LiveMatchEngine.Player> effectiveStarters,
                        List<String> assignedPositions,
                        Map<Long, OpponentIdentity> opponentIdentities) {

                // Compatibilité avec les anciennes sessions.
                public Team(
                                List<SquadPlayerResponse> squad,
                                List<Long> starterIds) {
                        this(squad, starterIds, null, null, Map.of());
                }

                public Team(
                                List<SquadPlayerResponse> squad,
                                List<Long> starterIds,
                                List<LiveMatchEngine.Player> effectiveStarters) {
                        this(squad, starterIds, effectiveStarters, null, Map.of());
                }

                public Team {
                        squad = squad.stream().map(player -> {
                                String position = normalizeLegacyPosition(player.position());
                                return position.equals(player.position()) ? player : new SquadPlayerResponse(
                                                player.id(), player.name(), position, player.overallRating(),
                                                player.cardTier(), player.clubLogoId());
                        }).toList();
                        starterIds = List.copyOf(starterIds);
                        opponentIdentities = opponentIdentities == null ? Map.of() : Map.copyOf(opponentIdentities);

                        if (effectiveStarters != null) {
                                effectiveStarters = List.copyOf(effectiveStarters);
                        }

                        if (assignedPositions != null) {
                                assignedPositions = assignedPositions.stream().map(Team::normalizeLegacyPosition).toList();
                        }
                }

                double averageOriginalRating() {
                        return squad.stream().filter(player -> starterIds.contains(player.id()))
                                        .mapToInt(SquadPlayerResponse::overallRating).average().orElse(Double.NaN);
                }

                private static String normalizeLegacyPosition(String position) {
                        return switch (position) {
                                case "DGL" -> "DG";
                                case "DDL" -> "DD";
                                default -> position;
                        };
                }

                static Team from(
                                List<SquadPlayerResponse> squad,
                                LiveMatchEngine.Lineup lineup) {
                        return from(squad, lineup, null, Map.of());
                }

                static Team from(
                                List<SquadPlayerResponse> squad,
                                LiveMatchEngine.Lineup lineup,
                                List<String> assignedPositions) {
                        return from(squad, lineup, assignedPositions, Map.of());
                }

                static Team from(List<SquadPlayerResponse> squad, LiveMatchEngine.Lineup lineup,
                                List<String> assignedPositions, Map<Long, OpponentIdentity> opponentIdentities) {

                        if (assignedPositions != null
                                        && assignedPositions.size() != 11) {
                                throw new IllegalArgumentException(
                                                "La formation doit contenir 11 postes.");
                        }

                        return new Team(
                                        squad,
                                        lineup.starters().stream()
                                                        .map(LiveMatchEngine.Player::id)
                                                        .toList(),
                                        lineup.starters(),
                                        assignedPositions,
                                        opponentIdentities);
                }
        }

        public record OpponentIdentity(long snapshotPlayerId, long catalogPlayerId) {
        }

        public record LiveProgress(
                        int minute,
                        int homeGoals,
                        int awayGoals,
                        boolean finished,
                        List<LiveEvent> events,
                        LineupView homeLineup,
                        LineupView awayLineup,
                        int endMinute,
                        Phase phase,
                        InteractiveShootout.View shootout) {
        }

        public enum Phase { PLAYING, SHOOTOUT, READY_TO_FINISH, OFFICIAL }

        public record LineupView(
                        List<Long> starterIds,
                        List<Long> benchIds,
                        int substitutionsRemaining,
                        Long goalkeeperId) {

                private static LineupView from(
                                LiveMatchEngine.Lineup lineup,
                                int substitutionsRemaining) {

                        return new LineupView(
                                        lineup.starters().stream()
                                                        .map(LiveMatchEngine.Player::id)
                                                        .toList(),

                                        lineup.bench().stream()
                                                        .map(LiveMatchEngine.Player::id)
                                                        .toList(),

                                        substitutionsRemaining,

                                        lineup.goalkeeperId());
                }
        }

        public record LiveEvent(
                        int minute,
                        String side,
                        String type,
                        long playerId,
                        Long incomingPlayerId) {
        }

        public static class SessionNotStartedException extends RuntimeException {
                public SessionNotStartedException() {
                        super("La session de match n'a pas encore été démarrée.");
                }
        }

        public static class InvalidTargetMinuteException extends RuntimeException {
                public InvalidTargetMinuteException() {
                        super("La minute cible est hors des limites de cette rencontre.");
                }
        }

        public static class InvalidSubstitutionException extends RuntimeException {
                public InvalidSubstitutionException(String message) {
                        super(message);
                }
        }

        public static class SubstitutionConflictException extends RuntimeException {
                public SubstitutionConflictException(String message) {
                        super(message);
                }
        }
}
