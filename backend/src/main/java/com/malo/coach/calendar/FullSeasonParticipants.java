package com.malo.coach.calendar;

import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.LeagueRepository;
import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;
import com.malo.coach.catalog.organization.RealClubRosterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
class FullSeasonParticipants {

    private final LeagueRepository leagues;
    private final RealClubRepository clubs;
    private final RealClubRosterRepository rosters;

    FullSeasonParticipants(LeagueRepository leagues, RealClubRepository clubs, RealClubRosterRepository rosters) {
        this.leagues = leagues;
        this.clubs = clubs;
        this.rosters = rosters;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Selection select(String country) {
        var domestic = Division.forCountry(country);
        var leagueIds = resolveLeagueIds(leagues.findAll());
        var catalog = clubs.findByLeague_IdIn(leagueIds.values());
        var clubIdsByKey = new HashMap<CatalogKey, RealClub>();
        var clubIdsByLeague = groupClubs(catalog, new HashSet<>(leagueIds.values()), clubIdsByKey);

        var eligible = new LinkedHashMap<Long, List<Long>>();
        long domesticLeagueId = leagueIds.get(domestic);
        long replaced = replacementId(domestic, domesticLeagueId, clubIdsByKey);
        for (var division : Division.values()) {
            long leagueId = leagueIds.get(division);
            if (division != domestic) {
                replacementId(division, leagueId, clubIdsByKey);
            }
            var ids = clubIdsByLeague.getOrDefault(leagueId, List.of());
            if (ids.size() != division.teamCount) {
                throw new IllegalStateException("Championnat " + division.leagueKey + " : "
                        + division.teamCount + " clubs attendus, " + ids.size() + " trouvés.");
            }
            if (division == domestic) {
                ids = ids.stream().filter(id -> id != replaced).toList();
            }
            eligible.put(leagueId, ids.stream().sorted().toList());
        }
        validateRosters(eligible);
        return new Selection(domesticLeagueId, replaced, eligible);
    }

    private static Map<Division, Long> resolveLeagueIds(List<League> catalog) {
        var ids = new LinkedHashMap<Division, Long>();
        var seen = new HashSet<Long>();
        for (var division : Division.values()) {
            var matches = catalog.stream()
                    .filter(league -> division.leagueKey.equals(new CatalogKey(league.getSource(), league.getSourceLeagueId())))
                    .toList();
            if (matches.size() != 1) {
                throw new IllegalStateException("Championnat catalogue absent ou ambigu : " + division.leagueKey + ".");
            }
            var league = matches.getFirst();
            if (league.getId() == null || league.getId() <= 0 || !seen.add(league.getId())
                    || !Short.valueOf((short) 1).equals(league.getDivisionLevel())) {
                throw new IllegalStateException("Première division catalogue invalide : " + division.leagueKey + ".");
            }
            ids.put(division, league.getId());
        }
        return ids;
    }

    private static Map<Long, List<Long>> groupClubs(List<RealClub> catalog, Set<Long> leagueIds,
                                                  Map<CatalogKey, RealClub> clubsByKey) {
        var byLeague = new HashMap<Long, List<Long>>();
        var seen = new HashSet<Long>();
        for (var club : catalog) {
            var key = new CatalogKey(club.getSource(), club.getSourceClubId());
            var leagueId = club.getLeague().getId();
            if (club.getId() == null || club.getId() <= 0 || !seen.add(club.getId())
                    || !key.isDefined() || clubsByKey.putIfAbsent(key, club) != null || !leagueIds.contains(leagueId)) {
                throw new IllegalStateException("Identité ou championnat invalide pour le club catalogue " + club.getId() + ".");
            }
            byLeague.computeIfAbsent(leagueId, ignored -> new ArrayList<>()).add(club.getId());
        }
        return byLeague;
    }

    private static long replacementId(Division division, long leagueId, Map<CatalogKey, RealClub> clubsByKey) {
        var club = clubsByKey.get(division.replacementKey);
        if (club == null) {
            throw new IllegalStateException("Club désigné absent du catalogue attendu : " + division.replacementKey + ".");
        }
        if (club.getLeague().getId() != leagueId) {
            throw new IllegalStateException("Club désigné rattaché au mauvais championnat : " + division.replacementKey + ".");
        }
        return club.getId();
    }

    private void validateRosters(Map<Long, List<Long>> eligible) {
        var expected = new HashMap<Long, Long>();
        eligible.forEach((leagueId, ids) -> ids.forEach(id -> expected.put(id, leagueId)));
        var seen = new HashSet<Long>();
        for (var roster : rosters.findByClubIds(expected.keySet())) {
            if (!Long.valueOf(roster.leagueId()).equals(expected.get(roster.clubId())) || !seen.add(roster.clubId())) {
                throw new IllegalStateException("Effectif catalogue incohérent pour le club réel " + roster.clubId() + ".");
            }
            if (!roster.canFieldEleven()) {
                throw new IllegalStateException("Effectif insuffisant pour le club réel " + roster.clubId() + ".");
            }
        }
        if (seen.size() != expected.size()) {
            throw new IllegalStateException("Des effectifs adverses sont absents du catalogue.");
        }
    }

    record Selection(long domesticLeagueId, long replacedRealClubId, Map<Long, List<Long>> eligibleRealClubIdsByLeague) {
        Selection {
            var copy = new LinkedHashMap<Long, List<Long>>();
            eligibleRealClubIdsByLeague.forEach((leagueId, ids) -> copy.put(leagueId, List.copyOf(ids)));
            eligibleRealClubIdsByLeague = Collections.unmodifiableMap(copy);
        }

        List<Long> domesticOpponents() {
            return eligibleRealClubIdsByLeague.get(domesticLeagueId);
        }

        List<EuropeanQualification.Participant> domesticParticipants() {
            List<EuropeanQualification.Participant> participants = new ArrayList<>();
            participants.add(new EuropeanQualification.Participant(domesticLeagueId, null));
            domesticOpponents().forEach(id -> participants.add(new EuropeanQualification.Participant(domesticLeagueId, id)));
            return List.copyOf(participants);
        }

        Map<Long, List<Long>> foreignParticipants() {
            var foreign = new LinkedHashMap<>(eligibleRealClubIdsByLeague);
            foreign.remove(domesticLeagueId);
            return Collections.unmodifiableMap(foreign);
        }
    }

    private enum Division {
        FRANCE("france", "api-football", "61", "1298", 18),
        ENGLAND("angleterre", "wikidata", "Q9448", "1346", 20),
        GERMANY("allemagne", "wikidata", "Q82595", "185", 18),
        ITALY("italie", "api-football", "135", "512", 20),
        SPAIN("espagne", "wikidata", "Q324867", "535", 20);

        private final String country;
        private final CatalogKey leagueKey;
        private final CatalogKey replacementKey;
        private final int teamCount;

        Division(String country, String leagueSource, String leagueSourceId, String clubSourceId, int teamCount) {
            this.country = country;
            this.leagueKey = new CatalogKey(leagueSource, leagueSourceId);
            this.replacementKey = new CatalogKey("api-football", clubSourceId);
            this.teamCount = teamCount;
        }

        static Division forCountry(String country) {
            String normalized = country == null ? "" : country.strip().toLowerCase(Locale.ROOT);
            for (var division : values()) {
                if (CareerSeasonService.catalogCountries(division.country).contains(normalized)) {
                    return division;
                }
            }
            throw new IllegalArgumentException("Championnat national inconnu pour cette carrière.");
        }
    }

    private record CatalogKey(String source, String id) {
        boolean isDefined() {
            return source != null && !source.isBlank() && id != null && !id.isBlank();
        }
    }
}
