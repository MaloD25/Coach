
package com.malo.coach.club;

import com.malo.coach.auth.User;
import com.malo.coach.auth.UserRepository;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;
import com.malo.coach.calendar.CareerSeasonService;
import com.malo.coach.calendar.LiveMatchSessionService;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;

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
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"coach.catalog.import.enabled=false",
        "coach.europa-league.enabled=false"})
@Testcontainers
@Transactional
class ClubLineupPersistenceIntegrationTest {

    private static final List<String> POSITIONS = List.of(
            "AG", "BU", "AD",
            "MC", "MDC", "MOC",
            "DG", "DC", "DC", "DD", "G",
            "AG", "DC"
    );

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
    private ClubRepository clubs;

    @Autowired
    private PlayerRepository players;

    @Autowired
    private ClubLineupRepository lineups;

    @Autowired
    private ClubLineupRepairService lineupRepair;

    @Autowired
    private CareerSeasonService seasons;

    @Autowired
    private LiveMatchSessionService liveMatches;

    @Test
    void repairsDepartedStarterInPostgresql() {

        var data = createClub("lineup-repair");

        long clubId = data.club().getId();
        long departingId = data.squad().get(7).getId();
        long replacementId = data.squad().get(12).getId();

        List<LineupSlot> before = initialLineup(data.squad());

        lineups.replaceClubLineup(clubId, before);

        // Le défenseur central titulaire quitte le club.
        data.club().applyPackRecruitment(
                Set.of(departingId),
                List.of()
        );

        clubs.flush();

        // PostgreSQL supprime l'emplacement devenu invalide
        // grâce à la contrainte ON DELETE CASCADE.
        assertEquals(10, lineups.findByClubId(clubId).size());

        // Réparer la composition à partir des joueurs restants.
        lineupRepair.repairAfterSquadChange(clubId);

        List<LineupSlot> after = lineups.findByClubId(clubId);

        assertEquals(11, after.size());

        Map<Integer, Long> bySlot = after.stream()
                .collect(Collectors.toMap(
                        LineupSlot::slotIndex,
                        LineupSlot::playerId
                ));

        // Le remplaçant prend la place du joueur parti.
        assertEquals(replacementId, bySlot.get(7));

        // Les dix autres titulaires restent identiques.
        for (LineupSlot original : before) {

            if (original.slotIndex() == 7) {
                continue;
            }

            assertEquals(
                    original.playerId(),
                    bySlot.get(original.slotIndex())
            );
        }

        assertFalse(bySlot.containsValue(departingId));
    }

    @Test
    void preservesKickoffAfterSavedLineupChanges() {

        var data = createClub("lineup-kickoff");

        String email = data.email();
        long clubId = data.club().getId();

        List<LineupSlot> originalLineup =
                initialLineup(data.squad());

        lineups.replaceClubLineup(
                clubId,
                originalLineup
        );

        // Créer une saison et récupérer le prochain match.
        var season = seasons.initializePilotSeason(email);

        var nextMatch = seasons.findNextMatch(email)
                .orElseThrow();

        long matchId = nextMatch.matchId();

        // Premier coup d'envoi : la composition est figée.
        var firstKickoff = liveMatches.start(email, matchId);

        List<Long> originalStarters = nextMatch.playerAtHome()
                ? firstKickoff.home().starterIds()
                : firstKickoff.away().starterIds();

        assertEquals(11, originalStarters.size());

        // Modifier la composition APRÈS le coup d'envoi.
        // Le deuxième AG remplace le premier AG.
        long newStarterId = data.squad().get(11).getId();

        List<LineupSlot> changedLineup = originalLineup.stream()
                .map(slot ->
                        slot.slotIndex() == 0
                                ? new LineupSlot(0, newStarterId)
                                : slot
                )
                .toList();

        lineups.replaceClubLineup(
                clubId,
                changedLineup
        );

        assertEquals(
                newStarterId,
                lineups.findByClubId(clubId).stream()
                        .filter(slot -> slot.slotIndex() == 0)
                        .findFirst()
                        .orElseThrow()
                        .playerId()
        );

        // Revenir au même match ne doit pas recréer son onze.
        var repeatedKickoff = liveMatches.start(email, matchId);

        assertEquals(firstKickoff, repeatedKickoff);

        // Même après un rechargement, la progression utilise
        // les joueurs présents au coup d'envoi initial.
        var progress = liveMatches.getProgress(email, matchId);

        List<Long> progressStarters = nextMatch.playerAtHome()
                ? progress.homeLineup().starterIds()
                : progress.awayLineup().starterIds();

        assertEquals(originalStarters, progressStarters);
        assertFalse(progressStarters.contains(newStarterId));
    }

    private TestClub createClub(String key) {

        String email = key + "@test.fr";

        User owner = users.saveAndFlush(
                new User(key, email, "hashedPassword")
        );

        Club club = new Club(
                owner,
                "Coach FC",
                "Coach Arena",
                "Montpellier",
                "France"
        );

        List<Player> squad = players.saveAllAndFlush(
                IntStream.range(0, POSITIONS.size())
                        .mapToObj(index ->
                                new Player(
                                        key + " Joueur " + index,
                                        POSITIONS.get(index),
                                        (short) 80
                                )
                        )
                        .toList()
        );

        club.applyPackRecruitment(Set.of(), squad);

        clubs.saveAndFlush(club);

        return new TestClub(email, club, squad);
    }

    private static List<LineupSlot> initialLineup(
            List<Player> squad) {

        return IntStream.range(0, 11)
                .mapToObj(index ->
                        new LineupSlot(
                                index,
                                squad.get(index).getId()
                        )
                )
                .toList();
    }

    private record TestClub(
            String email,
            Club club,
            List<Player> squad
    ) {
    }
}
