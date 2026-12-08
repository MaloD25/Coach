
package com.malo.coach.catalog.importer;

import com.malo.coach.support.IsolatedPostgres;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;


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
@IsolatedPostgres
class FootballOrganizationImportServiceTest {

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
