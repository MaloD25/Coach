package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.LeagueRepository;
import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;
import com.malo.coach.catalog.organization.RealClubRosterRepository;
import com.malo.coach.catalog.organization.RealClubRosterRepository.CatalogPlayer;
import com.malo.coach.catalog.organization.RealClubRosterRepository.Roster;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Collection;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FullSeasonParticipantsTest {

    private static final List<DivisionFixture> DIVISIONS = List.of(
            new DivisionFixture("France", 1, "api-football", "61", "1298", 18),
            new DivisionFixture("Angleterre", 2, "wikidata", "Q9448", "1346", 20),
            new DivisionFixture("Allemagne", 3, "wikidata", "Q82595", "185", 18),
            new DivisionFixture("Italie", 4, "api-football", "135", "512", 20),
            new DivisionFixture("Espagne", 5, "wikidata", "Q324867", "535", 20));

    private final LeagueRepository leagues = mock(LeagueRepository.class);
    private final RealClubRepository clubs = mock(RealClubRepository.class);
    private final RealClubRosterRepository rosters = mock(RealClubRosterRepository.class);
    private final FullSeasonParticipants service = new FullSeasonParticipants(leagues, clubs, rosters);
    private final List<League> catalogLeagues = new ArrayList<>();
    private final List<RealClub> catalogClubs = new ArrayList<>();

    @BeforeEach
    void prepareCatalog() {
        for (var division : DIVISIONS) {
            var league = new League("Championnat de test", division.country(), (short) 1,
                    division.source(), division.sourceId());
            ReflectionTestUtils.setField(league, "id", division.id());
            catalogLeagues.add(league);
            for (int index = 0; index < division.teamCount(); index++) {
                String sourceId = index == 0 ? division.replacementSourceId() : "test-" + division.clubId(index);
                var club = new RealClub("Même nom affiché", league, "api-football", sourceId);
                ReflectionTestUtils.setField(club, "id", division.clubId(index));
                catalogClubs.add(club);
            }
        }
        when(leagues.findAll()).thenReturn(catalogLeagues);
        when(clubs.findByLeague_IdIn(anyCollection())).thenReturn(catalogClubs);
        when(rosters.findByClubIds(anyCollection())).thenAnswer(call -> catalogClubs.stream()
                .filter(club -> call.<Collection<Long>>getArgument(0).contains(club.getId()))
                .map(FullSeasonParticipantsTest::playableRoster)
                .toList());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void selectsExactlyTheExpectedParticipants(int domesticIndex) {
        var domestic = DIVISIONS.get(domesticIndex);
        var selected = service.select(domestic.country());

        assertEquals(domestic.id(), selected.domesticLeagueId());
        assertEquals(domestic.clubId(0), selected.replacedRealClubId());
        assertEquals(domestic.teamCount() - 1, selected.domesticOpponents().size());
        assertEquals(domestic.teamCount(), selected.domesticParticipants().size());
        assertNull(selected.domesticParticipants().getFirst().realClubId());
        assertTrue(selected.domesticParticipants().stream().allMatch(participant -> participant.leagueId() == domestic.id()));
        assertEquals(selected.domesticOpponents(), selected.domesticParticipants().stream().skip(1)
                .map(EuropeanQualification.Participant::realClubId).toList());
        assertEquals(4, selected.foreignParticipants().size());

        for (var division : DIVISIONS) {
            var expected = IntStream.range(division.equals(domestic) ? 1 : 0, division.teamCount())
                    .mapToObj(division::clubId).toList();
            assertEquals(expected, selected.eligibleRealClubIdsByLeague().get(division.id()));
            if (!division.equals(domestic)) {
                assertEquals(expected, selected.foreignParticipants().get(division.id()));
            }
        }
        var eligible = selected.eligibleRealClubIdsByLeague().values().stream().flatMap(List::stream).toList();
        assertEquals(95, eligible.size());
        assertEquals(95, new HashSet<>(eligible).size());
        assertFalse(eligible.contains(selected.replacedRealClubId()));
        verify(leagues).findAll();
        verify(clubs).findByLeague_IdIn(argThat(ids ->
                new HashSet<>(ids).equals(Set.of(1L, 2L, 3L, 4L, 5L))));
        verify(rosters).findByClubIds(Set.copyOf(eligible));
    }

    @Test
    void isolatesCareersAndKeepsSelectionStableWhenCatalogOrderChanges() {
        var initialClubs = List.copyOf(catalogClubs);
        var initialLeagues = List.copyOf(catalogLeagues);
        var french = service.select(" France ");
        var english = service.select("ENGLAND");
        assertEquals(1L, french.domesticLeagueId());
        assertEquals(2L, english.domesticLeagueId());
        assertTrue(french.foreignParticipants().get(2L).contains(english.replacedRealClubId()));
        assertTrue(english.foreignParticipants().get(1L).contains(french.replacedRealClubId()));
        assertEquals(initialClubs, catalogClubs);
        assertEquals(initialLeagues, catalogLeagues);
        when(leagues.findAll()).thenReturn(initialLeagues.reversed());
        when(clubs.findByLeague_IdIn(anyCollection())).thenReturn(initialClubs.reversed());
        assertEquals(french, service.select("France"));
        assertEquals(english, service.select("Angleterre"));
        assertThrows(UnsupportedOperationException.class, () -> french.domesticOpponents().clear());
        assertThrows(UnsupportedOperationException.class, () -> french.eligibleRealClubIdsByLeague().clear());
        verify(rosters, times(4)).findByClubIds(anyCollection());
    }

    @Test
    void rejectsUnknownCountryBeforeReadingCatalog() {
        assertThrows(IllegalArgumentException.class, () -> service.select("Portugal"));
        verifyNoInteractions(leagues, clubs, rosters);
    }

    @Test
    void rejectsMissingLeague() {
        catalogLeagues.removeLast();
        assertCatalogError("absent ou ambigu");
    }

    @Test
    void rejectsAmbiguousLeagueKey() {
        catalogLeagues.add(catalogLeagues.getFirst());
        assertCatalogError("absent ou ambigu");
    }

    @Test
    void rejectsMissingReplacement() {
        catalogClubs.removeFirst();
        assertCatalogError("Club désigné absent");
    }

    @Test
    void rejectsReplacementInWrongLeague() {
        var club = catalogClubs.getFirst();
        club.updateFromCatalog(club.getName(), catalogLeagues.getLast());
        assertCatalogError("mauvais championnat");
    }

    @Test
    void rejectsIncompleteLeague() {
        catalogClubs.removeLast();
        assertCatalogError("20 clubs attendus, 19 trouvés");
    }

    @Test
    void rejectsDuplicateInternalId() {
        catalogClubs.add(catalogClubs.getLast());
        assertCatalogError("Identité ou championnat invalide");
    }

    @Test
    void rejectsDuplicateExternalKey() {
        var existing = catalogClubs.getLast();
        var duplicate = new RealClub("Autre nom", existing.getLeague(), existing.getSource(), existing.getSourceClubId());
        ReflectionTestUtils.setField(duplicate, "id", 999L);
        catalogClubs.add(duplicate);
        assertCatalogError("Identité ou championnat invalide");
    }

    @Test
    void rejectsUnplayableForeignRoster() {
        var opponent = catalogClubs.getLast();
        when(rosters.findByClubIds(anyCollection())).thenReturn(List.of(
                new Roster(opponent.getId(), opponent.getName(), opponent.getLeague().getId(), List.of())));
        assertCatalogError("Effectif insuffisant");
    }

    @Test
    void rejectsMissingRoster() {
        when(rosters.findByClubIds(anyCollection())).thenReturn(List.of());
        assertCatalogError("effectifs adverses sont absents");
    }

    @Test
    void rejectsRosterFromWrongLeague() {
        var roster = playableRoster(catalogClubs.getLast());
        when(rosters.findByClubIds(anyCollection())).thenReturn(List.of(
                new Roster(roster.clubId(), roster.clubName(), 1L, roster.players())));
        assertCatalogError("Effectif catalogue incohérent");
    }

    private void assertCatalogError(String message) {
        var error = assertThrows(IllegalStateException.class, () -> service.select("France"));
        assertTrue(error.getMessage().contains(message), error::getMessage);
    }

    private static Roster playableRoster(RealClub club) {
        var players = IntStream.range(0, 11)
                .mapToObj(index -> new CatalogPlayer(club.getId() * 100 + index, "Joueur",
                        index == 0 ? "G" : "DC", (short) 70))
                .toList();
        return new Roster(club.getId(), club.getName(), club.getLeague().getId(), players);
    }

    private record DivisionFixture(String country, long id, String source, String sourceId,
                                   String replacementSourceId, int teamCount) {
        long clubId(int index) {
            return id * 100 + index;
        }
    }
}
