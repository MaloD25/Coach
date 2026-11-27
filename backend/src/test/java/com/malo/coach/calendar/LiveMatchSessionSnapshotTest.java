
package com.malo.coach.calendar;

import com.malo.coach.catalog.player.CardTier;
import com.malo.coach.club.LineupFormation;
import com.malo.coach.club.SquadPlayerResponse;
import com.malo.coach.club.TacticCode;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class LiveMatchSessionSnapshotTest {

        @Test
        void preservesEffectiveRatingsAfterJsonSerialization() {

                var squad = new ArrayList<SquadPlayerResponse>();
                var starters = new ArrayList<LiveMatchEngine.Player>();

                for (int i = 0; i < 11; i++) {

                        var player = new SquadPlayerResponse(
                                        i + 1L,
                                        "Joueur " + i,
                                        LineupFormation.POSITIONS.get(i),
                                        (short) 80,
                                        CardTier.TITULAIRE);

                        squad.add(player);
                        starters.add(
                                        LiveMatchSetupService.toEnginePlayer(player));
                }

                // Simuler un joueur mal positionné :
                // sa note brute est 80 mais sa note
                // effective en match est 68.
                starters.set(
                                0,
                                new LiveMatchEngine.Player(
                                                1L,
                                                LiveMatchEngine.Role.MIDFIELDER,
                                                68));

                var initialLineup = new LiveMatchEngine.Lineup(
                                starters,
                                List.of());

                var snapshot = LiveMatchSessionService.Team.from(
                                squad,
                                initialLineup,
                                LineupFormation.POSITIONS);

                // Simuler l'enregistrement puis la lecture JSON.
                var mapper = new ObjectMapper();

                String json = mapper.writeValueAsString(snapshot);

                var restored = mapper.readValue(
                                json,
                                LiveMatchSessionService.Team.class);

                var restoredLineup = LiveMatchSessionService.toLineup(restored);

                // La note effective doit être conservée.
                assertEquals(
                                68,
                                restoredLineup.starters().get(0).rating());

                // Le rôle effectif aussi.
                assertEquals(
                                LiveMatchEngine.Role.MIDFIELDER,
                                restoredLineup.starters().get(0).role());

                // La note d'origine reste intacte.
                assertEquals(
                                80,
                                restored.squad().getFirst().overallRating());

                assertEquals(11, restoredLineup.starters().size());
                assertEquals(
                                LineupFormation.POSITIONS,
                                restored.assignedPositions());
        }

        @Test
        void substitutionUsesAssignedPositionFromSnapshot() {

                var squad = new ArrayList<SquadPlayerResponse>();
                var starters = new ArrayList<LiveMatchEngine.Player>();

                // Onze de départ avec des joueurs à leur poste naturel.
                for (int index = 0; index < 11; index++) {

                        var player = new SquadPlayerResponse(
                                        index + 1L,
                                        "Joueur " + index,
                                        LineupFormation.POSITIONS.get(index),
                                        (short) 80,
                                        CardTier.TITULAIRE);

                        squad.add(player);
                        starters.add(
                                        LiveMatchSetupService.toEnginePlayer(player));
                }

                // Remplaçant AD noté 90.
                var replacement = new SquadPlayerResponse(
                                12L,
                                "Ailier remplaçant",
                                "AD",
                                (short) 90,
                                CardTier.STAR);

                squad.add(replacement);

                var lineup = new LiveMatchEngine.Lineup(
                                starters,
                                List.of(
                                                LiveMatchSetupService.toEnginePlayer(
                                                                replacement)));

                var team = LiveMatchSessionService.Team.from(
                                squad,
                                lineup,
                                LineupFormation.POSITIONS);

                var engine = new LiveMatchEngine();

                var state = engine.start(lineup, lineup);

                var effectiveIncoming = LiveMatchSessionService.effectiveIncomingFor(
                                team,
                                state,
                                LiveMatchEngine.Side.HOME,
                                4L,
                                12L);

                assertNotNull(effectiveIncoming);

                // AD 90 aligné MC : note effective 78.
                assertEquals(78, effectiveIncoming.rating());

                assertEquals(
                                LiveMatchEngine.Role.MIDFIELDER,
                                effectiveIncoming.role());

                // La note brute du remplaçant ne change pas.
                assertEquals(90, replacement.overallRating());

                var updated = engine.substitute(
                                state,
                                LiveMatchEngine.Side.HOME,
                                4L,
                                12L,
                                effectiveIncoming);

                assertEquals(
                                78,
                                updated.home().starters().get(3).rating());
        }

        @Test
        void successiveSubstitutionsPreserveRatingsAfterResume() {

                var squad = new ArrayList<SquadPlayerResponse>();
                var starters = new ArrayList<LiveMatchEngine.Player>();

                for (int i = 0; i < 11; i++) {
                        var player = new SquadPlayerResponse(
                                        i + 1L,
                                        "Joueur " + i,
                                        LineupFormation.POSITIONS.get(i),
                                        (short) 80,
                                        CardTier.TITULAIRE);

                        squad.add(player);
                        starters.add(
                                        LiveMatchSetupService.toEnginePlayer(player));
                }

                var winger = new SquadPlayerResponse(
                                12L, "Ailier", "AD",
                                (short) 90, CardTier.STAR);

                var midfielder = new SquadPlayerResponse(
                                13L, "Milieu", "MC",
                                (short) 84, CardTier.TITULAIRE);

                squad.add(winger);
                squad.add(midfielder);

                var lineup = new LiveMatchEngine.Lineup(
                                starters,
                                List.of(
                                                LiveMatchSetupService.toEnginePlayer(winger),
                                                LiveMatchSetupService.toEnginePlayer(midfielder)));

                var snapshot = LiveMatchSessionService.Team.from(
                                squad,
                                lineup,
                                LineupFormation.POSITIONS);

                var engine = new LiveMatchEngine();
                var state = engine.start(lineup, lineup);

                assertEquals("MC", snapshot.assignedPositions().get(3));

                // Premier remplacement : AD 90 au poste MC.
                var firstIncoming = LiveMatchSessionService.effectiveIncomingFor(
                                snapshot,
                                state,
                                LiveMatchEngine.Side.HOME,
                                4L,
                                12L);

                var firstState = engine.substitute(
                                state,
                                LiveMatchEngine.Side.HOME,
                                4L,
                                12L,
                                firstIncoming);

                assertEquals(
                                78,
                                firstState.home().starters().get(3).rating());

                // Simuler la sauvegarde et la reprise en JSON.
                var mapper = new ObjectMapper();

                String stateJson = mapper.writeValueAsString(firstState);
                String teamJson = mapper.writeValueAsString(snapshot);

                var restoredState = mapper.readValue(
                                stateJson,
                                LiveMatchEngine.State.class);

                var restoredTeam = mapper.readValue(
                                teamJson,
                                LiveMatchSessionService.Team.class);

                assertEquals(
                                78,
                                restoredState.home().starters().get(3).rating());

                var secondIncoming = LiveMatchSessionService.effectiveIncomingFor(
                                restoredTeam,
                                restoredState,
                                LiveMatchEngine.Side.HOME,
                                12L,
                                13L);

                var finalState = engine.substitute(
                                restoredState,
                                LiveMatchEngine.Side.HOME,
                                12L,
                                13L,
                                secondIncoming);

                var finalPlayer = finalState.home()
                                .starters().get(3);

                assertEquals(13L, finalPlayer.id());
                assertEquals(84, finalPlayer.rating());

                assertEquals(
                                LiveMatchEngine.Role.MIDFIELDER,
                                finalPlayer.role());

                // Les deux remplacements sont bien enregistrés.
                long substitutions = finalState.events().stream()
                                .filter(event -> event.type() == LiveMatchEngine.EventType.SUBSTITUTION)
                                .count();

                assertEquals(2, substitutions);

                // Les notes du catalogue restent intactes.
                assertEquals(90, winger.overallRating());
                assertEquals(84, midfielder.overallRating());
        }

        @Test
        void preservesTacticAfterJsonSerialization() {

                var fixture = new CareerMatch(
                                42L,
                                "PILOT_LEAGUE",
                                "Ligue pilote",
                                1,
                                LocalDate.of(2026, 8, 15),
                                "Mon Club",
                                "Union Nord",
                                true,
                                null,
                                null,
                                null,
                                null);

                var team = new LiveMatchSessionService.Team(
                                List.of(),
                                List.of());

                var kickoff = new LiveMatchSessionService.Kickoff(
                                fixture,
                                team,
                                team,
                                0,
                                0,
                                0,
                                TacticCode.COMPACT_DEFENSE);

                var mapper = new ObjectMapper();

                String serialized = mapper.writeValueAsString(kickoff);

                var restored = mapper.readValue(
                                serialized,
                                LiveMatchSessionService.Kickoff.class);

                assertEquals(
                                TacticCode.COMPACT_DEFENSE,
                                restored.tacticCode());

                // Une ancienne session sans champ tacticCode
                // doit conserver un comportement compatible.
                String legacyJson = """
                                {
                                    "fixture": null,
                                    "home": null,
                                    "away": null,
                                    "minute": 0,
                                    "homeGoals": 0,
                                    "awayGoals": 0
                                }
                                """;

                var legacy = mapper.readValue(
                                legacyJson,
                                LiveMatchSessionService.Kickoff.class);

                assertEquals(
                                TacticCode.BALANCED,
                                legacy.tacticCode());
        }

        @Test
        void preservesStoppageTimeAfterJsonSerialization() {

                var mapper = new ObjectMapper();

                var kickoff = new LiveMatchSessionService.Kickoff(
                                null,
                                null,
                                null,
                                0,
                                0,
                                0,
                                96);

                String json = mapper.writeValueAsString(kickoff);

                var restored = mapper.readValue(
                                json,
                                LiveMatchSessionService.Kickoff.class);

                assertEquals(96, restored.endMinute());
        }

        @Test
        void oldKickoffWithoutEndMinuteDefaultsToNinety() {

                var mapper = new ObjectMapper();

                String legacyJson = """
                                {
                                  "fixture": null,
                                  "home": null,
                                  "away": null,
                                  "minute": 0,
                                  "homeGoals": 0,
                                  "awayGoals": 0
                                }
                                """;

                var restored = mapper.readValue(
                                legacyJson,
                                LiveMatchSessionService.Kickoff.class);

                assertEquals(90, restored.endMinute());
        }

        @Test
        void preservesDismissalsAndAssignedPositionsAfterReload() {

                var squad = new ArrayList<SquadPlayerResponse>();
                var starters = new ArrayList<LiveMatchEngine.Player>();

                for (int index = 0; index < 11; index++) {

                        var player = new SquadPlayerResponse(
                                        index + 1L,
                                        "Joueur " + index,
                                        LineupFormation.POSITIONS.get(index),
                                        (short) 80,
                                        CardTier.TITULAIRE);

                        squad.add(player);

                        starters.add(
                                        LiveMatchSetupService.toEnginePlayer(player));
                }

                var winger = new SquadPlayerResponse(
                                12L,
                                "Ailier",
                                "AD",
                                (short) 90,
                                CardTier.STAR);

                var midfielder = new SquadPlayerResponse(
                                13L,
                                "Milieu",
                                "MC",
                                (short) 84,
                                CardTier.TITULAIRE);

                squad.add(winger);
                squad.add(midfielder);

                var lineup = new LiveMatchEngine.Lineup(
                                starters,
                                List.of(
                                                LiveMatchSetupService.toEnginePlayer(winger),
                                                LiveMatchSetupService.toEnginePlayer(midfielder)));

                var team = LiveMatchSessionService.Team.from(
                                squad,
                                lineup,
                                LineupFormation.POSITIONS);

                var engine = new LiveMatchEngine();

                var kickoff = engine.start(lineup, lineup, 96);

                // Premier carton jaune pour le joueur 2.
                var warned = engine.advanceWithCard(
                                kickoff,
                                LiveMatchEngine.Side.HOME,
                                2L,
                                LiveMatchEngine.EventType.YELLOW_CARD);

                // Deuxième jaune : expulsion.
                var dismissed = engine.advanceWithCard(
                                warned,
                                LiveMatchEngine.Side.HOME,
                                2L,
                                LiveMatchEngine.EventType.YELLOW_CARD);

                assertEquals(10, dismissed.home().starters().size());

                // Simuler l'enregistrement et le rechargement de la session.
                var mapper = new ObjectMapper();

                String stateJson = mapper.writeValueAsString(dismissed);

                String teamJson = mapper.writeValueAsString(team);

                var restored = mapper.readValue(
                                stateJson,
                                LiveMatchEngine.State.class);

                var restoredTeam = mapper.readValue(
                                teamJson,
                                LiveMatchSessionService.Team.class);

                assertEquals(dismissed, restored);

                assertEquals(96, restored.endMinute());

                assertEquals(10, restored.home().starters().size());

                assertEquals(
                                2,
                                restored.yellowCardsFor(
                                                LiveMatchEngine.Side.HOME,
                                                2L));

                assertTrue(
                                restored.isDismissed(
                                                LiveMatchEngine.Side.HOME,
                                                2L));

                assertFalse(restored.home().starters().stream()
                                .anyMatch(player -> player.id() == 2L));

                assertFalse(restored.home().bench().stream()
                                .anyMatch(player -> player.id() == 2L));

                // Un joueur expulsé ne peut pas être remplacé.
                assertThrows(
                                IllegalArgumentException.class,
                                () -> LiveMatchSessionService.effectiveIncomingFor(
                                                restoredTeam,
                                                restored,
                                                LiveMatchEngine.Side.HOME,
                                                2L,
                                                12L));

                // Le joueur 4 occupe toujours le poste MC,
                // malgré le décalage des indices.
                var effectiveIncoming = LiveMatchSessionService.effectiveIncomingFor(
                                restoredTeam,
                                restored,
                                LiveMatchEngine.Side.HOME,
                                4L,
                                12L);

                assertEquals(78, effectiveIncoming.rating());

                assertEquals(
                                LiveMatchEngine.Role.MIDFIELDER,
                                effectiveIncoming.role());

                var substituted = engine.substitute(
                                restored,
                                LiveMatchEngine.Side.HOME,
                                4L,
                                12L,
                                effectiveIncoming);

                assertEquals(10, substituted.home().starters().size());

                assertEquals(
                                4,
                                substituted.substitutionsRemaining(
                                                LiveMatchEngine.Side.HOME));

                // Un deuxième remplacement doit conserver le même poste.
                var secondIncoming = LiveMatchSessionService.effectiveIncomingFor(
                                restoredTeam,
                                substituted,
                                LiveMatchEngine.Side.HOME,
                                12L,
                                13L);

                assertEquals(84, secondIncoming.rating());

                assertEquals(
                                LiveMatchEngine.Role.MIDFIELDER,
                                secondIncoming.role());

                assertTrue(
                                substituted.isDismissed(
                                                LiveMatchEngine.Side.HOME,
                                                2L));
        }
}
