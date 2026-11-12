
package com.malo.coach.catalog.importer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.malo.coach.catalog.importer.FootballOrganizationImportService;
import com.malo.coach.catalog.organization.LeagueRepository;
import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import(FootballOrganizationImportService.class)
@Testcontainers
class FootballOrganizationImportServiceTest {

    @Container
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void configureDatabase(
            DynamicPropertyRegistry registry) {

        registry.add(
                "spring.datasource.url", postgres::getJdbcUrl
        );
        registry.add(
                "spring.datasource.username", postgres::getUsername
        );
        registry.add(
                "spring.datasource.password", postgres::getPassword
        );
    }

    @Autowired
    private FootballOrganizationImportService importService;

    @Autowired
    private LeagueRepository leagueRepository;

    @Autowired
    private RealClubRepository clubRepository;

    @Test
    void shouldImportOrganizationsWithoutDuplicates() {
        var first = importService.importPilot();

        assertEquals(3, first.leaguesCreated());
        assertEquals(3, first.clubsCreated());
        assertEquals(3, leagueRepository.count());
        assertEquals(3, clubRepository.count());

        RealClub madrid = clubRepository
                .findBySourceAndSourceClubId("wikidata", "Q8682")
                .orElseThrow();

        assertEquals("Real Madrid", madrid.getName());
        assertEquals("La Liga", madrid.getLeague().getName());

        var second = importService.importPilot();

        assertEquals(0, second.leaguesCreated());
        assertEquals(0, second.clubsCreated());
        assertEquals(3, second.leaguesUpdated());
        assertEquals(3, second.clubsUpdated());

        assertEquals(3, leagueRepository.count());
        assertEquals(3, clubRepository.count());
    }
}
