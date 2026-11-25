
package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        properties = "coach.catalog.import.enabled=false"
)
@Testcontainers
class ClubPlayerRemovalIntegrationTest {

    @Container
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(
            DynamicPropertyRegistry registry) {

        registry.add(
                "spring.datasource.url",
                postgres::getJdbcUrl);

        registry.add(
                "spring.datasource.username",
                postgres::getUsername);

        registry.add(
                "spring.datasource.password",
                postgres::getPassword);
    }

    @Autowired
    private UserRepository users;

    @Autowired
    private ClubRepository clubs;

    @Autowired
    private PlayerRepository players;

    @Autowired
    private ClubLineupRepository lineups;

    @Autowired
    private ClubPlayerRemovalService removalService;

    private static final List<String> FORMATION_POSITIONS =
            LineupFormation.positionsFor(FormationCode.F433);

    @Test
    void removesStarterAndReplacesHimInPostgresql() {

        // 11 titulaires + 1 ailier + 1 gardien.
        var positions = new ArrayList<>(FORMATION_POSITIONS);
        positions.add("AG");
        positions.add("G");

        var data = createClub("removal-starter", positions);

        long removedId = data.playerIds().get(0);
        long replacementId = data.playerIds().get(11);

        // Supprimer l'ailier gauche titulaire.
        removalService.removePlayer(data.email(), removedId);

        // Le joueur ne fait plus partie du club.
        var ownedIds = clubs.findSquadPlayerIds(data.clubId());

        assertEquals(12, ownedIds.size());
        assertFalse(ownedIds.contains(removedId));

        // Sa fiche reste dans le catalogue général.
        assertTrue(players.existsById(removedId));

        // Le remplaçant prend la place du titulaire.
        var savedLineup = lineups.findByClubId(data.clubId());

        assertEquals(11, savedLineup.size());

        assertEquals(
                replacementId,
                savedLineup.get(0).playerId());

        // Les dix autres titulaires restent identiques.
        for (int index = 1; index < 11; index++) {
            assertEquals(
                    data.playerIds().get(index),
                    savedLineup.get(index).playerId());
        }
    }

    @Test
    void refusesToRemoveTheLastGoalkeeper() {

        // 11 titulaires + 1 ailier remplaçant.
        var positions = new ArrayList<>(FORMATION_POSITIONS);
        positions.add("AG");

        var data = createClub("removal-goalkeeper", positions);

        long goalkeeperId = data.playerIds().get(10);

        var originalLineup =
                lineups.findByClubId(data.clubId());

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> removalService.removePlayer(
                        data.email(),
                        goalkeeperId));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        // Aucune modification dans PostgreSQL.
        assertEquals(
                12,
                clubs.findSquadPlayerIds(data.clubId()).size());

        assertTrue(
                clubs.findSquadPlayerIds(data.clubId())
                        .contains(goalkeeperId));

        assertEquals(
                originalLineup,
                lineups.findByClubId(data.clubId()));
    }

    @Test
    void rollsBackRemovalWhenLineupCannotBeRepaired() {

        // 11 titulaires + 1 gardien remplaçant.
        // Aucun joueur de champ disponible pour remplacer
        // un titulaire retiré.
        var positions = new ArrayList<>(FORMATION_POSITIONS);
        positions.add("G");

        var data = createClub("removal-rollback", positions);

        long removedId = data.playerIds().get(0);

        var originalLineup =
                lineups.findByClubId(data.clubId());

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> removalService.removePlayer(
                        data.email(),
                        removedId));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        // La transaction doit avoir été annulée.
        var ownedIds = clubs.findSquadPlayerIds(data.clubId());

        assertEquals(12, ownedIds.size());
        assertTrue(ownedIds.contains(removedId));

        // La composition d'origine doit être intacte.
        assertEquals(
                originalLineup,
                lineups.findByClubId(data.clubId()));
    }

    private TestClub createClub(
            String key,
            List<String> positions) {

        String email = key + "@test.fr";

        User owner = users.saveAndFlush(
                new User(
                        key,
                        email,
                        "hashedPassword"));

        // Créer les joueurs du test.
        List<Player> squad = players.saveAllAndFlush(
                IntStream.range(0, positions.size())
                        .mapToObj(index -> new Player(
                                key + " Joueur " + index,
                                positions.get(index),
                                (short) 80))
                        .toList());

        Club club = new Club(
                owner,
                "Coach FC",
                "Coach Arena",
                "Montpellier",
                "France");

        club.applyPackRecruitment(
                Set.of(),
                squad);

        clubs.saveAndFlush(club);

        // Enregistrer les 11 premiers joueurs
        // comme titulaires.
        var initialLineup = IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        squad.get(index).getId()))
                .toList();

        lineups.replaceClubLineup(
                club.getId(),
                initialLineup);

        return new TestClub(
                email,
                club.getId(),
                squad.stream()
                        .map(Player::getId)
                        .toList());
    }

    private record TestClub(
            String email,
            long clubId,
            List<Long> playerIds) {
    }
}
