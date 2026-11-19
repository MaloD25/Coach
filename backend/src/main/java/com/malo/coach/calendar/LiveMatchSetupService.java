package com.malo.coach.calendar;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.ClubService;
import com.malo.coach.club.SquadPlayerResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

@Service
public class LiveMatchSetupService {

    // Même ordre que sur la page Effectif, avec deux places en défense centrale.
    private static final List<String> FORMATION = List.of(
            "AG", "BU", "AD", "MC", "MDC", "MOC", "DG", "DC", "DC", "DD", "G");

    private static final List<String> FIRST_NAMES = List.of(
            "Hugo", "Louis", "Nolan", "Adam", "Sacha", "Tom", "Noé", "Jules", "Léo", "Ilyes", "Axel",
            "Nils", "Théo", "Yanis", "Rayan", "Victor", "Rémi", "Malo", "Samir", "Arthur", "Paul", "Enzo");

    private static final List<String> LAST_NAMES = List.of(
            "Leclerc", "Moreau", "Garnier", "Mercier", "Dubois", "Leroy", "Bernard", "Perrin");

    private final CareerSeasonService seasons;
    private final ClubService clubs;
    private final LiveMatchEngine engine = new LiveMatchEngine();

    public LiveMatchSetupService(CareerSeasonService seasons, ClubService clubs) {
        this.seasons = seasons;
        this.clubs = clubs;
    }

    @Transactional(readOnly = true)
    public Setup prepare(String ownerEmail, long matchId) {
        CareerMatch fixture = seasons.findNextMatch(ownerEmail)
                .filter(match -> match.matchId() == matchId)
                .orElseThrow(CareerMatchSimulationService.MatchNotPlayableException::new);

        List<SquadPlayerResponse> ownSquad = clubs.getMySquad(ownerEmail)
                .orElseThrow(() -> new IllegalStateException("L'effectif du club est introuvable."));
        LiveMatchEngine.Lineup ownLineup = selectLineup(ownSquad);

        boolean playerAtHome = fixture.playerAtHome();
        String opponent = playerAtHome ? fixture.awayTeam() : fixture.homeTeam();
        List<SquadPlayerResponse> opponentSquad = createOpponentSquad(opponent, ownSquad);
        LiveMatchEngine.Lineup opponentLineup = selectLineup(opponentSquad);

        return new Setup(
                fixture,
                playerAtHome ? ownSquad : opponentSquad,
                playerAtHome ? opponentSquad : ownSquad,
                engine.start(
                        playerAtHome ? ownLineup : opponentLineup,
                        playerAtHome ? opponentLineup : ownLineup));
    }

    private static LiveMatchEngine.Lineup selectLineup(List<SquadPlayerResponse> squad) {
        var available = new ArrayList<>(squad);
        var starters = new ArrayList<SquadPlayerResponse>(FORMATION.size());

        // Premier passage : remplir chaque poste avec un joueur qui l'occupe.
        for (String position : FORMATION) {
            starters.add(takeFirst(available, player -> position.equals(player.position())));
        }

        // Second passage : compléter les postes vacants. Le gardien reste obligatoire.
        for (int i = 0; i < starters.size(); i++) {
            if (starters.get(i) != null) {
                continue;
            }

            var role = roleOf(FORMATION.get(i));
            var replacement = takeFirst(available, player -> roleOf(player.position()) == role);

            if (replacement == null && role != LiveMatchEngine.Role.GOALKEEPER) {
                replacement = takeFirst(
                        available, player -> roleOf(player.position()) != LiveMatchEngine.Role.GOALKEEPER);
            }
            if (replacement == null) {
                throw new IllegalStateException(
                        "L'effectif ne permet pas d'aligner 11 joueurs dont un gardien.");
            }

            starters.set(i, replacement);
        }

        return new LiveMatchEngine.Lineup(
                starters.stream().map(LiveMatchSetupService::toEnginePlayer).toList(),
                available.stream().map(LiveMatchSetupService::toEnginePlayer).toList());
    }

    private static SquadPlayerResponse takeFirst(
            List<SquadPlayerResponse> players, Predicate<SquadPlayerResponse> matches) {
        for (int i = 0; i < players.size(); i++) {
            if (matches.test(players.get(i))) {
                return players.remove(i);
            }
        }
        return null;
    }

    static LiveMatchEngine.Player toEnginePlayer(SquadPlayerResponse player) {
        return new LiveMatchEngine.Player(player.id(), roleOf(player.position()), player.overallRating());
    }

    private static LiveMatchEngine.Role roleOf(String position) {
        return switch (position) {
            case "G" -> LiveMatchEngine.Role.GOALKEEPER;
            case "DG", "DC", "DD" -> LiveMatchEngine.Role.DEFENDER;
            case "MDC", "MC", "MOC" -> LiveMatchEngine.Role.MIDFIELDER;
            case "AG", "BU", "AD" -> LiveMatchEngine.Role.FORWARD;
            default -> throw new IllegalArgumentException("Poste inconnu : " + position);
        };
    }

    private static List<SquadPlayerResponse> createOpponentSquad(
            String teamName, List<SquadPlayerResponse> ownSquad) {
        var random = new Random(teamName.hashCode());
        var usedIds = new HashSet<Long>();
        ownSquad.forEach(player -> usedIds.add(player.id()));

        var players = new ArrayList<SquadPlayerResponse>();
        long id = 1;

        for (int i = 0; i < FORMATION.size() * 2; i++) {
            while (!usedIds.add(id)) {
                id++;
            }

            String name = FIRST_NAMES.get(i) + " " + LAST_NAMES.get(random.nextInt(LAST_NAMES.size()));
            short rating = (short) ((i < FORMATION.size() ? 68 : 62) + random.nextInt(11));

            players.add(new SquadPlayerResponse(
                    id++, name, FORMATION.get(i % FORMATION.size()), rating, CardTier.fromRating(rating)));
        }

        return List.copyOf(players);
    }

    record Setup(
            CareerMatch fixture,
            List<SquadPlayerResponse> homeSquad,
            List<SquadPlayerResponse> awaySquad,
            LiveMatchEngine.State state) {
        Setup {
            homeSquad = List.copyOf(homeSquad);
            awaySquad = List.copyOf(awaySquad);
        }
    }
}