
package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        properties = "coach.catalog.import.enabled=false"
)
@Testcontainers
@Transactional
class ClubTeamStrengthIntegrationTest {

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
    private ClubMatchConfigurationService configurations;

    @Autowired
    private ClubTeamStrengthService strengthService;

    @Autowired
    private EntityManager entityManager;

    @Test
    void usesSavedFormationAndLineupWithoutMovingPlayers() {

        String email = "strength-integration@test.fr";

        // 1. Créer un utilisateur.
        User owner = users.saveAndFlush(
                new User(
                        "StrengthManager",
                        email,
                        "hashedPassword"));

        // 2. Créer 11 joueurs au poste naturel.
        List<String> positions =
                LineupFormation.positionsFor(FormationCode.F433);

        List<Player> squad = players.saveAllAndFlush(
                IntStream.range(0, 11)
                        .mapToObj(index -> new Player(
                                "Joueur " + index,
                                positions.get(index),
                                (short) 90))
                        .toList());

        // 3. Créer le club avec ces joueurs.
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

        // 4. Enregistrer le onze titulaire.
        List<LineupSlot> originalLineup =
                IntStream.range(0, 11)
                        .mapToObj(index -> new LineupSlot(
                                index,
                                squad.get(index).getId()))
                        .toList();

        lineups.replaceClubLineup(
                club.getId(),
                originalLineup);

        // 5. Calculer la puissance initiale en 4-3-3.
        var initial = strengthService.calculateForClub(email);

        assertEquals(
                90.0,
                initial.averageRating(),
                0.001);

        assertEquals(11, initial.players().size());

        // 6. Changer uniquement la formation et la tactique.
        configurations.updateConfiguration(
                email,
                new ClubMatchConfigurationService.MatchConfiguration(
                        FormationCode.F352,
                        TacticCode.FAST_COUNTER));

        // Forcer l'enregistrement puis relire PostgreSQL.
        clubs.flush();
        entityManager.clear();

        // 7. Recalculer la puissance en 3-5-2.
        var changed = strengthService.calculateForClub(email);

        // Le premier joueur reste à l'emplacement 0.
        var firstPlayer = changed.players().get(0);

        assertEquals(
                squad.get(0).getId(),
                firstPlayer.playerId());

        // Il était AG et son emplacement est maintenant BU.
        assertEquals("AG", firstPlayer.naturalPosition());
        assertEquals("BU", firstPlayer.assignedPosition());

        // AG noté 90 en BU : note effective de 86.
        assertEquals(86, firstPlayer.effectiveRating());

        // La nouvelle formation entraîne des malus.
        assertTrue(
                changed.averageRating()
                        < initial.averageRating());

        // 8. Les identifiants des titulaires restent identiques.
        assertEquals(
                initial.players().stream()
                        .map(TeamStrengthCalculator.PlayerRating::playerId)
                        .toList(),
                changed.players().stream()
                        .map(TeamStrengthCalculator.PlayerRating::playerId)
                        .toList());

        // 9. Vérifier la composition directement en PostgreSQL.
        assertEquals(
                originalLineup,
                lineups.findByClubId(club.getId()));
    }
}
