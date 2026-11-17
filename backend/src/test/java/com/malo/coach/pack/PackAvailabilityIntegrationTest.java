package com.malo.coach.pack;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.club.Club;
import com.malo.coach.club.ClubRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "coach.catalog.import.enabled=false")
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class PackAvailabilityIntegrationTest {

    private static final String URL = "/api/clubs/me/packs/availability";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private ClubRepository clubs;
    @Autowired private PackOpeningRepository openings;

    @Test
    @WithMockUser(username = "first-pack@test.fr")
    void firstPackIsReadyEvenIfAnotherClubOpenedOne() throws Exception {
        createClub("first-pack@test.fr");
        Club otherClub = createClub("other-pack@test.fr");
        openings.saveAndFlush(new PackOpening(otherClub, Instant.now()));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.nextAvailableAt").doesNotExist());
    }

    @Test
    @WithMockUser(username = "cooldown@test.fr")
    void countdownUsesTheMostRecentOpening() throws Exception {
        Club club = createClub("cooldown@test.fr");
        Instant latest = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(60);

        openings.saveAndFlush(new PackOpening(club, latest));
        openings.saveAndFlush(new PackOpening(club, latest.minusSeconds(3600)));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.nextAvailableAt").value(latest.plusSeconds(1200).toString()));
    }

    @Test
    @WithMockUser(username = "no-club@test.fr")
    void returns204WhenUserHasNoClub() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isNoContent());
    }

    @Test
    void rejectsAnonymousRequests() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isForbidden());
    }

    private Club createClub(String email) {
        User owner = users.saveAndFlush(
                new User(email.substring(0, email.indexOf('@')), email, "hashedPassword"));

        return clubs.saveAndFlush(
                new Club(owner, "Coach FC", "Coach Arena", "Montpellier", "France"));
    }
}