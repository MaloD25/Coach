package com.malo.coach.calendar;

import com.malo.coach.catalog.player.PlayerPosition;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.ClubService;
import com.malo.coach.club.SquadPlayerResponse;
import com.malo.coach.club.DefaultLineupSelector;
import com.malo.coach.club.ClubLineupService;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;
import com.malo.coach.club.LineupFormation;
import com.malo.coach.club.ClubTeamStrengthService;
import com.malo.coach.calendar.LiveMatchSessionService.OpponentIdentity;
import com.malo.coach.club.TeamStrengthCalculator;
import com.malo.coach.club.PositionRatingCalculator;

import java.util.Comparator;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;

@Service
public class LiveMatchSetupService {

        // Même ordre que sur la page Effectif, avec deux places en défense centrale.
        private static final List<String> FORMATION = LineupFormation.POSITIONS;

        private static final List<String> FIRST_NAMES = List.of(
                        "Hugo", "Louis", "Nolan", "Adam", "Sacha", "Tom", "Noé", "Jules", "Léo", "Ilyes", "Axel",
                        "Nils", "Théo", "Yanis", "Rayan", "Victor", "Rémi", "Malo", "Samir", "Arthur", "Paul", "Enzo");

        private static final List<String> LAST_NAMES = List.of(
                        "Leclerc", "Moreau", "Garnier", "Mercier", "Dubois", "Leroy", "Bernard", "Perrin");

        private final CareerSeasonService seasons;
        private final ClubService clubs;
        private final LiveMatchEngine engine = new LiveMatchEngine();
        private final ClubLineupService lineups;
        private final ClubTeamStrengthService teamStrength;
        private final CareerOpponentMatchService opponents;

        public LiveMatchSetupService(
                        CareerSeasonService seasons,
                        ClubService clubs,
                        ClubLineupService lineups,
                        ClubTeamStrengthService teamStrength,
                        CareerOpponentMatchService opponents) {

                this.seasons = seasons;
                this.clubs = clubs;
                this.lineups = lineups;
                this.teamStrength = teamStrength;
                this.opponents = opponents;
        }

        @Transactional
        Setup prepare(String ownerEmail, long matchId, CareerCalendarRepository.PlayableFixture playable) {
                CareerMatch fixture = seasons.findNextMatch(ownerEmail)
                                .filter(match -> match.matchId() == matchId)
                                .orElseThrow(CareerMatchSimulationService.MatchNotPlayableException::new);

                List<SquadPlayerResponse> ownSquad = clubs.getMySquad(ownerEmail)
                                .orElseThrow(() -> new IllegalStateException("L'effectif du club est introuvable."));

                var savedSlots = lineups.getOrInitializeMyLineup(ownerEmail);

                // Calcule les notes effectives selon la formation
                // et les postes occupés par les titulaires.
                var strength = teamStrength.calculateForClub(ownerEmail);

                List<String> playerAssignedPositions = strength.players().stream()
                                .sorted(Comparator.comparingInt(
                                                TeamStrengthCalculator.PlayerRating::slotIndex))
                                .map(TeamStrengthCalculator.PlayerRating::assignedPosition)
                                .toList();

                LiveMatchEngine.Lineup ownLineup = selectSavedLineup(ownSquad, savedSlots, strength);

                boolean playerAtHome = fixture.playerAtHome();
                String opponent = playerAtHome ? fixture.awayTeam() : fixture.homeTeam();
                var opposition = playable.realOpponent()
                                ? realOpposition(opponents.load(playable.careerClubId(), List.of(playable.opponentTeamId()))
                                                .get(playable.opponentTeamId()), ownSquad)
                                : pilotOpposition(opponent, ownSquad);
                var opponentSquad = opposition.squad();
                var opponentLineup = opposition.lineup();

                return new Setup(
                                fixture,
                                playerAtHome ? ownSquad : opponentSquad,
                                playerAtHome ? opponentSquad : ownSquad,
                                engine.start(
                                                playerAtHome ? ownLineup : opponentLineup,
                                                playerAtHome ? opponentLineup : ownLineup),
                                playerAssignedPositions,
                                opposition.identities());

        }

        private static Opposition pilotOpposition(String name, List<SquadPlayerResponse> ownSquad) {
                var squad = createOpponentSquad(name, ownSquad);
                return new Opposition(squad, selectLineup(squad), Map.of());
        }

        private static Opposition realOpposition(CareerOpponentLineupService.Lineup lineup,
                        List<SquadPlayerResponse> ownSquad) {
                var reservedIds = new HashSet<Long>();
                ownSquad.forEach(player -> reservedIds.add(player.id()));
                var identities = new LinkedHashMap<Long, OpponentIdentity>();
                var squad = new ArrayList<SquadPlayerResponse>();
                var starters = new ArrayList<LiveMatchEngine.Player>();
                var bench = new ArrayList<LiveMatchEngine.Player>();

                var selected = new ArrayList<>(lineup.starters().stream()
                                .map(CareerOpponentLineupService.Starter::player).toList());
                selected.addAll(lineup.substitutes());
                long participantId = 1;
                for (int index = 0; index < selected.size(); index++) {
                        var player = selected.get(index);
                        while (!reservedIds.add(participantId)) participantId++;
                        identities.put(participantId, new OpponentIdentity(player.snapshotPlayerId(), player.catalogPlayerId()));
                        var displayed = new SquadPlayerResponse(participantId++, player.name(), player.naturalPosition(),
                                        player.overallRating(), CardTier.fromRating(player.overallRating()),
                                        player.catalogClubLogoId());
                        squad.add(displayed);
                        if (index < lineup.starters().size()) {
                                var starter = lineup.starters().get(index);
                                starters.add(new LiveMatchEngine.Player(displayed.id(), roleOf(starter.assignedPosition()),
                                                starter.effectiveRating()));
                        } else {
                                bench.add(toEnginePlayer(displayed));
                        }
                }
                return new Opposition(squad, new LiveMatchEngine.Lineup(starters, bench), identities);
        }

        private record Opposition(List<SquadPlayerResponse> squad, LiveMatchEngine.Lineup lineup,
                        Map<Long, OpponentIdentity> identities) {
        }

        private static LiveMatchEngine.Lineup selectSavedLineup(
                        List<SquadPlayerResponse> squad,
                        List<LineupSlot> slots,
                        TeamStrengthCalculator.TeamStrength strength) {

                if (slots.size() != LineupFormation.POSITIONS.size()) {
                        throw new IllegalStateException(
                                        "La composition du club doit contenir 11 titulaires.");
                }

                Map<Long, SquadPlayerResponse> playersById = squad.stream()
                                .collect(Collectors.toMap(
                                                SquadPlayerResponse::id,
                                                player -> player));

                // Notes effectives des titulaires calculées
                // à partir de la formation sauvegardée.
                Map<Long, TeamStrengthCalculator.PlayerRating> ratingsById = strength.players().stream()
                                .collect(Collectors.toMap(
                                                TeamStrengthCalculator.PlayerRating::playerId,
                                                rating -> rating));

                List<LineupSlot> orderedSlots = slots.stream()
                                .sorted(Comparator.comparingInt(LineupSlot::slotIndex))
                                .toList();

                var starterIds = new HashSet<Long>();
                var starters = new ArrayList<LiveMatchEngine.Player>();

                for (int index = 0; index < orderedSlots.size(); index++) {

                        LineupSlot slot = orderedSlots.get(index);

                        if (slot.slotIndex() != index) {
                                throw new IllegalStateException(
                                                "Les emplacements de la composition sont invalides.");
                        }

                        SquadPlayerResponse player = playersById.get(slot.playerId());

                        if (player == null) {
                                throw new IllegalStateException(
                                                "Un titulaire n'appartient plus à l'effectif.");
                        }

                        if (!starterIds.add(player.id())) {
                                throw new IllegalStateException(
                                                "Un joueur apparaît plusieurs fois dans le onze.");
                        }

                        boolean goalkeeperSlot = index == 10;
                        boolean goalkeeperPlayer = "G".equals(player.position());

                        if (goalkeeperSlot != goalkeeperPlayer) {
                                throw new IllegalStateException(
                                                "La position du gardien est invalide.");
                        }

                        var rating = ratingsById.get(player.id());

                        if (rating == null || rating.slotIndex() != index) {
                                throw new IllegalStateException(
                                                "Les notes effectives ne correspondent pas à la composition.");
                        }

                        // Le rôle correspond au poste occupé sur le terrain,
                        // et non au poste naturel du joueur.
                        starters.add(new LiveMatchEngine.Player(
                                        player.id(),
                                        roleOf(rating.assignedPosition()),
                                        rating.effectiveRating()));

                }

                var bench = squad.stream()
                                .filter(player -> !starterIds.contains(player.id()))
                                .map(LiveMatchSetupService::toEnginePlayer)
                                .toList();

                return new LiveMatchEngine.Lineup(starters, bench);
        }

        static LiveMatchEngine.Lineup selectLineup(
                        List<SquadPlayerResponse> squad) {

                var selection = DefaultLineupSelector.select(squad);

                return new LiveMatchEngine.Lineup(
                                selection.starters().stream()
                                                .map(LiveMatchSetupService::toEnginePlayer)
                                                .toList(),
                                selection.substitutes().stream()
                                                .map(LiveMatchSetupService::toEnginePlayer)
                                                .toList());
        }

        static LiveMatchEngine.Player toEnginePlayer(SquadPlayerResponse player) {
                return new LiveMatchEngine.Player(player.id(), roleOf(player.position()), player.overallRating());
        }

        static LiveMatchEngine.Player toEnginePlayer(
                        SquadPlayerResponse player,
                        String assignedPosition) {

                int effectiveRating = PositionRatingCalculator.effectiveRating(
                                player.overallRating(),
                                player.position(),
                                assignedPosition);

                return new LiveMatchEngine.Player(
                                player.id(),
                                roleOf(assignedPosition),
                                effectiveRating);
        }

        private static LiveMatchEngine.Role roleOf(String position) {
                return LiveMatchEngine.Role.valueOf(PlayerPosition.valueOf(position).family().name());
        }

        static List<SquadPlayerResponse> createOpponentSquad(
                        String teamName,
                        List<SquadPlayerResponse> ownSquad) {

                // Niveau de référence du club adverse.
                int teamRating = PilotOpponentCatalog.ratingFor(teamName);

                // Même club = mêmes tirages de joueurs.
                var random = new Random(teamName.hashCode());

                var usedIds = new HashSet<Long>();

                ownSquad.forEach(player -> usedIds.add(player.id()));

                var players = new ArrayList<SquadPlayerResponse>();

                long id = 1;

                // Générer 11 titulaires et 11 remplaçants.
                for (int i = 0; i < FORMATION.size() * 2; i++) {

                        while (!usedIds.add(id)) {
                                id++;
                        }

                        String name = FIRST_NAMES.get(i)
                                        + " "
                                        + LAST_NAMES.get(
                                                        random.nextInt(LAST_NAMES.size()));

                        // Les remplaçants sont légèrement moins forts.
                        boolean starter = i < FORMATION.size();

                        int benchPenalty = starter ? 0 : 6;

                        // Variation individuelle entre -4 et +4.
                        int variation = random.nextInt(9) - 4;

                        int calculatedRating = Math.clamp(
                                        teamRating - benchPenalty + variation,
                                        0,
                                        100);

                        short rating = (short) calculatedRating;

                        players.add(new SquadPlayerResponse(
                                        id++,
                                        name,
                                        FORMATION.get(i % FORMATION.size()),
                                        rating,
                                        CardTier.fromRating(rating)));
                }

                return List.copyOf(players);
        }

        record Setup(
                        CareerMatch fixture,
                        List<SquadPlayerResponse> homeSquad,
                        List<SquadPlayerResponse> awaySquad,
                        LiveMatchEngine.State state,
                        List<String> playerAssignedPositions,
                        Map<Long, OpponentIdentity> opponentIdentities) {

                Setup {
                        homeSquad = List.copyOf(homeSquad);
                        awaySquad = List.copyOf(awaySquad);
                        playerAssignedPositions = List.copyOf(playerAssignedPositions);
                        opponentIdentities = Map.copyOf(opponentIdentities);

                        if (playerAssignedPositions.size() != 11) {
                                throw new IllegalArgumentException(
                                                "La formation doit contenir 11 postes.");
                        }
                }
        }

}
