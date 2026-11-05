
package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class ClubRepositoryTest {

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
    private ClubRepository clubRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldSaveClubAndFindItByOwner() {

        User owner = userRepository.saveAndFlush(
                new User("ManagerTest", "manager@test.fr", "hashedPassword")
        );

        Club club = new Club(
                owner,
                "Coach FC",
                "Coach Arena",
                "Montpellier",
                "France"
        );

        clubRepository.saveAndFlush(club);

        entityManager.clear();

        Club savedClub = clubRepository
                .findByOwner_Id(owner.getId())
                .orElseThrow();

        assertEquals("Coach FC", savedClub.getName());
        assertEquals("Coach Arena", savedClub.getStadiumName());
        assertEquals(owner.getId(), savedClub.getOwner().getId());

        assertTrue(clubRepository.existsByOwner_Id(owner.getId()));
    }

    @Test
    void shouldRejectTwoClubsForSameUser() {

        User owner = userRepository.saveAndFlush(
                new User("ManagerTest2", "manager2@test.fr", "hashedPassword")
        );

        Club firstClub = new Club(
                owner, "Coach FC", "Arena 1", "Montpellier", "France"
        );

        clubRepository.saveAndFlush(firstClub);

        Club secondClub = new Club(
                owner, "Second FC", "Arena 2", "Lyon", "France"
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> clubRepository.saveAndFlush(secondClub)
        );
    }
}
