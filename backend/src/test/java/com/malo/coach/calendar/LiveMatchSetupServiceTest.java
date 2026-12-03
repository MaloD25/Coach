
package com.malo.coach.calendar;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.ClubLineupService;
import com.malo.coach.club.ClubLineupRepository.LineupSlot;
import com.malo.coach.club.ClubService;
import com.malo.coach.club.SquadPlayerResponse;
import com.malo.coach.club.ClubTeamStrengthService;
import com.malo.coach.club.TeamStrengthCalculator;
import com.malo.coach.club.FormationCode;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveMatchSetupServiceTest {

        private static final String OWNER = "coach@example.test";
        private static final long MATCH_ID = 42L;

        private final CareerSeasonService seasons = mock(CareerSeasonService.class);

        private final ClubService clubs = mock(ClubService.class);

        private final ClubLineupService lineups = mock(ClubLineupService.class);

        private final ClubTeamStrengthService teamStrength = mock(ClubTeamStrengthService.class);

        private final CareerCalendarRepository.PlayableFixture pilot = mock(CareerCalendarRepository.PlayableFixture.class);

        // Important : créer le service APRÈS tous ses mocks.
        private final LiveMatchSetupService setup = new LiveMatchSetupService(
                        seasons,
                        clubs,
                        lineups,
                        teamStrength,
                        mock(CareerOpponentMatchService.class));

        // -------------------------------------------------------
        // DONNÉES COMMUNES AUX TESTS
        // -------------------------------------------------------

        private void givenOwnSquadAndLineup(
                        List<SquadPlayerResponse> squad,
                        List<Long> starterIds) {

                when(clubs.getMySquad(OWNER))
                                .thenReturn(Optional.of(squad));

                List<LineupSlot> slots = IntStream
                                .range(0, starterIds.size())
                                .mapToObj(index -> new LineupSlot(
                                                index,
                                                starterIds.get(index)))
                                .toList();

                when(lineups.getOrInitializeMyLineup(OWNER))
                                .thenReturn(slots);

                var starters = IntStream.range(0, starterIds.size())
                                .mapToObj(index -> {

                                        long playerId = starterIds.get(index);

                                        var player = squad.stream()
                                                        .filter(candidate -> candidate.id() == playerId)
                                                        .findFirst()
                                                        .orElseThrow();

                                        return new TeamStrengthCalculator.Starter(
                                                        index,
                                                        player.id(),
                                                        player.position(),
                                                        player.overallRating());
                                })
                                .toList();

                var strength = TeamStrengthCalculator.calculate(
                                FormationCode.F433,
                                starters);

                when(teamStrength.calculateForClub(OWNER))
                                .thenReturn(strength);

        }

        private static CareerMatch fixture(
                        String code,
                        String name,
                        boolean playerAtHome) {

                return new CareerMatch(
                                MATCH_ID,
                                code,
                                name,
                                1,
                                LocalDate.of(2026, 9, 9),
                                playerAtHome ? "Mon Club" : "Union Nord",
                                playerAtHome ? "Union Nord" : "Mon Club",
                                playerAtHome,
                                null,
                                null,
                                null,
                                null);
        }

        private static SquadPlayerResponse player(
                        long id,
                        String position) {

                return new SquadPlayerResponse(
                                id,
                                "Joueur " + id,
                                position,
                                (short) 80,
                                CardTier.TITULAIRE);
        }

        private static List<SquadPlayerResponse> ownSquad() {

                return List.of(
                                player(1, "AG"),
                                player(2, "BU"),
                                player(3, "AD"),
                                player(4, "MC"),
                                player(5, "MDC"),
                                player(6, "MOC"),
                                player(7, "DG"),
                                player(8, "DC"),
                                player(9, "DC"),
                                player(10, "DD"),
                                player(11, "G"),
                                player(12, "G"),
                                player(13, "DC"));
        }

        // -------------------------------------------------------
        // TEST 1 : MATCH À DOMICILE
        // -------------------------------------------------------

        @Test
        void selectsWideMidfieldersForBothWingsAndAppliesTheSameRatingInLiveAndQuickPlay() {
                var squad = new ArrayList<>(ownSquad());
                squad.set(0, player(1, "MG"));
                squad.set(2, player(3, "MD"));
                var lineup = LiveMatchSetupService.selectLineup(squad);
                assertEquals(1L, lineup.starters().get(0).id());
                assertEquals(3L, lineup.starters().get(2).id());
                var starters = IntStream.range(0, 11)
                                .mapToObj(index -> {
                                        var player = squad.get(index);
                                        return new TeamStrengthCalculator.Starter(
                                                        index, player.id(), player.position(), player.overallRating());
                                }).toList();
                var quick = TeamStrengthCalculator.calculate(FormationCode.F433, starters);
                for (int slot : List.of(0, 2)) {
                        var live = LiveMatchSetupService.toEnginePlayer(squad.get(slot), quick.players().get(slot).assignedPosition());
                        assertEquals(80, live.rating());
                        assertEquals(quick.players().get(slot).effectiveRating(), live.rating());
                }
        }

        @Test
        void preparesALeagueMatchWithTheRealSquadAtHome() {

                var own = ownSquad();

                var match = fixture(
                                "PILOT_LEAGUE",
                                "Ligue pilote",
                                true);

                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(match));

                givenOwnSquadAndLineup(own, List.of(
                                1L, 2L, 3L,
                                4L, 5L, 6L,
                                7L, 8L, 9L, 10L,
                                11L));

                var ready = setup.prepare(OWNER, MATCH_ID, pilot);

                assertEquals(match, ready.fixture());
                assertEquals(own, ready.homeSquad());

                assertEquals(
                                11,
                                ready.state().home().starters().size());

                assertEquals(
                                List.of(12L, 13L),
                                ready.state().home().bench().stream()
                                                .map(LiveMatchEngine.Player::id)
                                                .toList());

                assertEquals(22, ready.awaySquad().size());

                assertTrue(
                                ready.awaySquad().stream().noneMatch(bot -> own.stream().anyMatch(
                                                player -> player.id().equals(bot.id()))));

                assertEquals(0, ready.state().minute());
                assertTrue(ready.state().events().isEmpty());
        }

        // -------------------------------------------------------
        // TEST 2 : MATCH À L'EXTÉRIEUR
        // -------------------------------------------------------

        @Test
        void putsTheRealSquadOnTheAwaySideForACupFixture() {

                var own = ownSquad();

                var match = fixture(
                                "NATIONAL_CUP",
                                "Coupe nationale",
                                false);

                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(match));

                givenOwnSquadAndLineup(own, List.of(
                                1L, 2L, 3L,
                                4L, 5L, 6L,
                                7L, 8L, 9L, 10L,
                                11L));

                var ready = setup.prepare(OWNER, MATCH_ID, pilot);

                assertEquals(own, ready.awaySquad());

                assertEquals(
                                11L,
                                ready.state().away().starters().getLast().id());

                assertEquals(
                                11,
                                ready.state().home().starters().size());

                assertEquals(
                                ready.homeSquad(),
                                setup.prepare(OWNER, MATCH_ID, pilot).homeSquad());
        }

        // -------------------------------------------------------
        // TEST 3 : MATCH NON AUTORISÉ
        // -------------------------------------------------------

        @Test
        void refusesARequestForAMatchThatIsNotNext() {

                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(
                                                fixture(
                                                                "PILOT_LEAGUE",
                                                                "Ligue pilote",
                                                                true)));

                assertThrows(
                                CareerMatchSimulationService.MatchNotPlayableException.class,
                                () -> setup.prepare(OWNER, MATCH_ID + 1, pilot));

                verifyNoInteractions(clubs, lineups);
        }

        // -------------------------------------------------------
        // TEST 4 : ABSENCE D'UN POSTE NATUREL
        // -------------------------------------------------------

        @Test
        void fillsAMissingPositionFromTheBenchAndKeepsTheNaturalStarters() {

                var own = ownSquad().stream()
                                .filter(player -> !player.position().equals("DD"))
                                .toList();

                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(
                                                fixture(
                                                                "PILOT_LEAGUE",
                                                                "Ligue pilote",
                                                                true)));

                // Le défenseur central 13 occupe l'emplacement DD.
                givenOwnSquadAndLineup(own, List.of(
                                1L, 2L, 3L,
                                4L, 5L, 6L,
                                7L, 8L, 9L, 13L,
                                11L));

                var lineup = setup.prepare(OWNER, MATCH_ID, pilot).state().home();

                assertEquals(11, lineup.starters().size());

                assertEquals(
                                13L,
                                lineup.starters().get(9).id());

                assertEquals(
                                11L,
                                lineup.starters().getLast().id());

                assertEquals(
                                List.of(12L),
                                lineup.bench().stream()
                                                .map(LiveMatchEngine.Player::id)
                                                .toList());
        }

        // -------------------------------------------------------
        // TEST 5 : UTILISATION DES TITULAIRES SAUVEGARDÉS
        // -------------------------------------------------------

        @Test
        void usesSavedStartersInsteadOfAutomaticSelection() {

                var own = ownSquad();

                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(
                                                fixture(
                                                                "PILOT_LEAGUE",
                                                                "Ligue pilote",
                                                                true)));

                // Le joueur 13 remplace le joueur 8.
                // Le gardien 12 remplace le gardien 11.
                givenOwnSquadAndLineup(own, List.of(
                                1L, 2L, 3L,
                                4L, 5L, 6L,
                                7L, 13L, 9L, 10L,
                                12L));

                var ready = setup.prepare(OWNER, MATCH_ID, pilot);

                var starterIds = ready.state().home().starters().stream()
                                .map(LiveMatchEngine.Player::id)
                                .toList();

                assertEquals(
                                List.of(
                                                1L, 2L, 3L,
                                                4L, 5L, 6L,
                                                7L, 13L, 9L, 10L,
                                                12L),
                                starterIds);

                var benchIds = ready.state().home().bench().stream()
                                .map(LiveMatchEngine.Player::id)
                                .toList();

                assertEquals(
                                List.of(8L, 11L),
                                benchIds);

                verify(lineups).getOrInitializeMyLineup(OWNER);
        }

        // -------------------------------------------------------
        // TEST 6 : COMPOSITION SAUVEGARDÉE À L'EXTÉRIEUR
        // -------------------------------------------------------

        @Test
        void usesSavedLineupWhenPlayingAway() {

                var own = ownSquad();

                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(
                                                fixture(
                                                                "NATIONAL_CUP",
                                                                "Coupe nationale",
                                                                false)));

                // Le deuxième gardien est titulaire.
                givenOwnSquadAndLineup(own, List.of(
                                1L, 2L, 3L,
                                4L, 5L, 6L,
                                7L, 8L, 9L, 10L,
                                12L));

                var ready = setup.prepare(OWNER, MATCH_ID, pilot);

                var awayStarters = ready.state().away().starters().stream()
                                .map(LiveMatchEngine.Player::id)
                                .toList();

                assertEquals(12L, awayStarters.getLast());

                assertFalse(awayStarters.contains(11L));

                assertEquals(
                                11,
                                ready.state().home().starters().size());
        }

        @Test
        void generatesStableOpponentRatings() {

                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(
                                                fixture(
                                                                "PILOT_LEAGUE",
                                                                "Ligue pilote",
                                                                true)));

                givenOwnSquadAndLineup(
                                ownSquad(),
                                IntStream.rangeClosed(1, 11)
                                                .mapToObj(index -> (long) index)
                                                .toList());

                var first = setup.prepare(OWNER, MATCH_ID, pilot);
                var second = setup.prepare(OWNER, MATCH_ID, pilot);

                // Le même club conserve les mêmes joueurs.
                assertEquals(first.awaySquad(), second.awaySquad());

                assertEquals(22, first.awaySquad().size());

                // Union Nord possède une référence de 77.
                // Ses titulaires doivent être notés entre 73 et 81.
                var starters = first.awaySquad().subList(0, 11);

                assertTrue(starters.stream()
                                .allMatch(player -> player.overallRating() >= 73
                                                && player.overallRating() <= 81));

                // Ses remplaçants sont notés entre 67 et 75.
                var substitutes = first.awaySquad().subList(11, 22);

                assertTrue(substitutes.stream()
                                .allMatch(player -> player.overallRating() >= 67
                                                && player.overallRating() <= 75));
        }

        @Test
        void strongerOpponentHasHigherAverageRating() {

                givenOwnSquadAndLineup(
                                ownSquad(),
                                IntStream.rangeClosed(1, 11)
                                                .mapToObj(index -> (long) index)
                                                .toList());

                // Premier match contre FC Valmont.
                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(
                                                fixtureAgainst("FC Valmont")));

                var strong = setup.prepare(OWNER, MATCH_ID, pilot);

                // Deuxième match contre AS Lormont.
                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(
                                                fixtureAgainst("AS Lormont")));

                var weak = setup.prepare(OWNER, MATCH_ID, pilot);

                double strongAverage = strong.state().away()
                                .starters().stream()
                                .mapToInt(LiveMatchEngine.Player::rating)
                                .average()
                                .orElseThrow();

                double weakAverage = weak.state().away()
                                .starters().stream()
                                .mapToInt(LiveMatchEngine.Player::rating)
                                .average()
                                .orElseThrow();

                assertTrue(
                                strongAverage > weakAverage,
                                "FC Valmont doit être plus fort que l'AS Lormont.");
        }

        @Test
        void appliesPositionPenaltyDuringLiveMatchSetup() {

                var own = ownSquad();

                when(seasons.findNextMatch(OWNER))
                                .thenReturn(Optional.of(
                                                fixture(
                                                                "PILOT_LEAGUE",
                                                                "Ligue pilote",
                                                                true)));

                // Le joueur 3 (AD) occupe le poste AG.
                // Le joueur 1 (AG) occupe le poste AD.
                givenOwnSquadAndLineup(own, List.of(
                                3L, 2L, 1L,
                                4L, 5L, 6L,
                                7L, 8L, 9L, 10L,
                                11L));

                var ready = setup.prepare(OWNER, MATCH_ID, pilot);

                var starters = ready.state().home().starters();

                assertEquals(3L, starters.get(0).id());

                // AD aligné AG : une pénalité d'un point.
                assertEquals(78, starters.get(0).rating());

                // Le joueur à son poste naturel garde sa note.
                assertEquals(80, starters.get(1).rating());

                // L'autre ailier subit également une pénalité.
                assertTrue(starters.get(2).rating() < 80);

                assertEquals(11, starters.size());
        }

        private static CareerMatch fixtureAgainst(String opponent) {

                return new CareerMatch(
                                MATCH_ID,
                                "PILOT_LEAGUE",
                                "Ligue pilote",
                                1,
                                LocalDate.of(2026, 9, 9),
                                "Mon Club",
                                opponent,
                                true,
                                null,
                                null,
                                null,
                                null);
        }

}
