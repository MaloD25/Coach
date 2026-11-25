
package com.malo.coach.calendar;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;
import com.malo.coach.club.ClubLineupService;
import com.malo.coach.club.ClubTeamStrengthService;
import com.malo.coach.club.LineupFormation;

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
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "coach.catalog.import.enabled=false")
@Testcontainers
@Transactional
class MatchStrengthIntegrationTest {

    @Container
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private UserRepository users;

    @Autowired
    private PlayerRepository players;

    @Autowired
    private ClubRepository clubs;

    @Autowired
    private ClubLineupService lineups;

    @Autowired
    private ClubTeamStrengthService teamStrength;

    private final MatchScoreSimulator simulator =
            new MatchScoreSimulator();

    @Test
    void strongerStartingElevenImprovesMatchResults() {

        String email = "strength-impact@test.fr";

        var owner = users.saveAndFlush(
                new User("strength-impact", email, "hashedPassword"));

        // 11 joueurs à 70 et 11 joueurs à 90.
        var squad = players.saveAllAndFlush(
                IntStream.range(0, 22)
                        .mapToObj(index -> new Player(
                                "Strength Test " + index,
                                LineupFormation.POSITIONS.get(index % 11),
                                (short) (index < 11 ? 70 : 90)))
                        .toList());

        var club = new Club(
                owner,
                "Strength FC",
                "Coach Arena",
                "Montpellier",
                "France");

        club.applyPackRecruitment(Set.of(), squad);
        clubs.saveAndFlush(club);

        // Première composition : 11 joueurs notés 70.
        lineups.saveMyLineup(email, makeLineup(squad, 0));

        double weakStrength =
                teamStrength.calculateForClub(email)
                        .averageRating();

        // Deuxième composition : 11 joueurs notés 90.
        lineups.saveMyLineup(email, makeLineup(squad, 11));

        double strongStrength =
                teamStrength.calculateForClub(email)
                        .averageRating();

        assertTrue(strongStrength > weakStrength);

        // Même adversaire de référence : Union Nord (77).
        double opponentStrength =
                PilotOpponentCatalog.ratingFor("Union Nord");

        var weakRandom = new Random(2026);
        var strongRandom = new Random(2026);

        int weakWins = 0;
        int strongWins = 0;

        int simulations = 10_000;

        for (int i = 0; i < simulations; i++) {

            var weakScore = simulator.simulate(
                    weakStrength,
                    opponentStrength,
                    weakRandom);

            var strongScore = simulator.simulate(
                    strongStrength,
                    opponentStrength,
                    strongRandom);

            if (weakScore.homeGoals() > weakScore.awayGoals()) {
                weakWins++;
            }

            if (strongScore.homeGoals() > strongScore.awayGoals()) {
                strongWins++;
            }
        }

        assertTrue(
                strongWins > weakWins,
                "Le onze le plus fort doit gagner plus souvent.");
    }

    private static List<LineupSlot> makeLineup(
            List<Player> squad,
            int offset) {

        return IntStream.range(0, 11)
                .mapToObj(index -> new LineupSlot(
                        index,
                        squad.get(offset + index).getId()))
                .toList();
    }
}
