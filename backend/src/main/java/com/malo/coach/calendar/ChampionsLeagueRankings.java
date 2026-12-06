package com.malo.coach.calendar;

import com.malo.coach.calendar.CareerOpponentRosterService.SnapshotPlayer;
import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.LeagueRepository;
import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;
import com.malo.coach.catalog.organization.RealClubRosterRepository;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

@Component
class ChampionsLeagueRankings {
    private static final List<String> COUNTRIES = List.of("france", "angleterre", "allemagne", "espagne", "italie");

    private final LeagueRepository leagues;
    private final RealClubRepository clubs;
    private final RealClubRosterRepository rosters;
    private final ChampionsLeagueCalendarRepository calendar;
    private final CareerOpponentLineupService lineups;
    private final MatchScoreSimulator simulator;

    ChampionsLeagueRankings(LeagueRepository leagues, RealClubRepository clubs, RealClubRosterRepository rosters,
                           ChampionsLeagueCalendarRepository calendar, CareerOpponentLineupService lineups,
                           MatchScoreSimulator simulator) {
        this.leagues = leagues;
        this.clubs = clubs;
        this.rosters = rosters;
        this.calendar = calendar;
        this.lineups = lineups;
        this.simulator = simulator;
    }

    Map<String, Long> firstDivisions() {
        Map<String, Long> found = new HashMap<>();
        for (var league : leagues.findAll()) {
            if (!Short.valueOf((short) 1).equals(league.getDivisionLevel())) continue;
            String country = league.getCountry().strip().toLowerCase(Locale.ROOT);
            COUNTRIES.stream().filter(key -> CareerSeasonService.catalogCountries(key).contains(country))
                    .findFirst().ifPresent(key -> {
                        if (found.putIfAbsent(key, league.getId()) != null) {
                            throw new IllegalStateException("Plusieurs premières divisions européennes pour " + key + ".");
                        }
                    });
        }
        return found;
    }

    Map<Long, List<Long>> resolve(long careerClubId, String domesticCountry, long domesticLeagueId,
                                  Set<Long> leagueIds, Map<Long, List<Long>> sportingRankings,
                                  boolean useInitialReference, RandomGenerator random) {
        var divisions = validateLeagues(domesticCountry, domesticLeagueId, leagueIds);
        if (!leagueIds.containsAll(sportingRankings.keySet())) {
            throw new IllegalArgumentException("Un classement concerne un championnat hors du tirage.");
        }
        var catalog = clubs.findByLeague_IdIn(leagueIds);
        var eligible = eligibleRosters(careerClubId, catalog);
        var candidates = catalog.stream().filter(club -> eligible.containsKey(club.getId()))
                .collect(Collectors.groupingBy(club -> club.getLeague().getId()));
        if (useInitialReference) {
            var historical = InitialEuropeanRankings.load();
            return divisions.stream().collect(Collectors.toMap(League::getId, league -> {
                var key = new InitialEuropeanRankings.Key(league.getSource(), league.getSourceLeagueId());
                var ordered = historical.get(key);
                if (ordered == null) {
                    throw new IllegalStateException("Référence européenne 2025-2026 absente pour " + league.getName() + ".");
                }
                var eligibleIds = candidates.getOrDefault(league.getId(), List.of()).stream()
                        .filter(club -> club.getSource() != null)
                        .collect(Collectors.toMap(club -> new InitialEuropeanRankings.Key(
                                club.getSource(), club.getSourceClubId()), RealClub::getId));
                return ordered.stream().filter(eligibleIds::containsKey).map(eligibleIds::get).toList();
            }));
        }
        Map<Long, List<Long>> rankings = new HashMap<>();
        for (long leagueId : leagueIds.stream().sorted().toList()) {
            var leagueClubs = candidates.getOrDefault(leagueId, List.of());
            if (sportingRankings.containsKey(leagueId)) {
                var ranking = List.copyOf(sportingRankings.get(leagueId));
                var ids = leagueClubs.stream().map(RealClub::getId).collect(Collectors.toSet());
                if (!ids.containsAll(ranking)) {
                    throw new IllegalArgumentException("Le classement contient un club sans effectif jouable dans ce championnat.");
                }
                rankings.put(leagueId, ranking);
            } else {
                rankings.put(leagueId, provisional(leagueClubs, eligible, random));
            }
        }
        return rankings;
    }

    List<Long> eligibleClubIds(long careerClubId, long leagueId) {
        return eligibleRosters(careerClubId, clubs.findByLeague_IdIn(Set.of(leagueId))).keySet().stream().sorted().toList();
    }

    private Map<Long, List<SnapshotPlayer>> eligibleRosters(long careerClubId, List<RealClub> catalog) {
        var clubIds = catalog.stream().map(RealClub::getId).toList();
        var squads = calendar.existingSnapshots(careerClubId, clubIds);
        var missing = clubIds.stream().filter(id -> !squads.containsKey(id)).toList();
        Map<Long, List<SnapshotPlayer>> eligible = new HashMap<>(squads);
        for (var roster : rosters.findByClubIds(missing)) {
            if (roster.canFieldEleven()) {
                eligible.put(roster.clubId(), roster.players().stream().map(player -> new SnapshotPlayer(
                        player.catalogPlayerId(), player.catalogPlayerId(), player.name(), player.naturalPosition(),
                        player.overallRating())).toList());
            }
        }
        return eligible;
    }

    private List<League> validateLeagues(String domesticCountry, long domesticLeagueId, Set<Long> leagueIds) {
        var selected = leagues.findAllById(leagueIds);
        var domesticAliases = CareerSeasonService.catalogCountries(domesticCountry);
        Set<String> countries = new HashSet<>();
        boolean domesticFound = false;
        for (var league : selected) {
            String country = league.getCountry().strip().toLowerCase(Locale.ROOT);
            String countryKey = COUNTRIES.stream().filter(key -> CareerSeasonService.catalogCountries(key).contains(country))
                    .findFirst().orElse("");
            if (countryKey.isEmpty() || !Short.valueOf((short) 1).equals(league.getDivisionLevel())
                    || !countries.add(countryKey)) {
                throw new IllegalArgumentException("Le tirage exige une première division par pays du catalogue européen.");
            }
            if (league.getId() == domesticLeagueId) {
                domesticFound = domesticAliases.contains(country);
            }
        }
        if (leagueIds.size() != COUNTRIES.size() || countries.size() != COUNTRIES.size() || !domesticFound) {
            throw new IllegalArgumentException("Le tirage exige cinq championnats, dont celui du club utilisateur.");
        }
        return selected;
    }

    private List<Long> provisional(List<RealClub> clubs, Map<Long, List<SnapshotPlayer>> squads, RandomGenerator random) {
        var ordered = clubs.stream().sorted(Comparator.comparingLong(RealClub::getId)).toList();
        var table = new ForeignLeagueTable(ordered.stream()
                .map(club -> new ForeignLeagueTable.Club(club.getId(), club.getName())).toList());
        var strengths = ordered.stream().collect(Collectors.toMap(RealClub::getId,
                club -> lineups.select(squads.get(club.getId())).effectiveStrength()));
        for (var home : ordered) {
            for (var away : ordered) {
                if (home == away) continue;
                var score = simulator.simulate(strengths.get(home.getId()), strengths.get(away.getId()), random);
                table.record(home.getId(), away.getId(), score.homeGoals(), score.awayGoals());
            }
        }
        return table.standings().stream().map(ForeignLeagueTable.Standing::clubId).toList();
    }
}
