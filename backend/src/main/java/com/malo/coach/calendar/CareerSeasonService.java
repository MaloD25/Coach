package com.malo.coach.calendar;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;

import com.malo.coach.club.ClubRepository;
import com.malo.coach.club.Club;
import com.malo.coach.catalog.organization.RealClubRosterRepository;
import com.malo.coach.catalog.organization.RealClubRosterRepository.EligibleClub;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CareerSeasonService {

        public static final LocalDate PILOT_START = LocalDate.of(2026, 8, 15);

        private final ClubRepository clubs;
        private final CareerCalendarRepository calendar;
        private final CareerCompetitionJournal competitionJournal;
        private final RealClubRosterRepository realClubs;
        private final CareerOpponentRosterService opponents;
        private final ChampionsLeagueCalendarService european;
        private final ChampionsLeaguePlayService europeanPlay;
        private final CareerForeignLeagueSimulator foreignLeagues;
        private final CareerAwardService awards;
        private final BallonOrSnapshotRepository snapshots;
        private final BallonOrCompetitionPaths competitionPaths;
        private final FullSeasonCreationService fullSeasons;
        private final SportingSeasonProgressService progression;
        private final boolean fullSeasonAdoption;
        private final LeagueScheduleGenerator generator = new LeagueScheduleGenerator();

        public CareerSeasonService(
                        ClubRepository clubs,
                        CareerCalendarRepository calendar,
                        CareerCompetitionJournal competitionJournal,
                        RealClubRosterRepository realClubs, CareerOpponentRosterService opponents,
                        ChampionsLeagueCalendarService european, ChampionsLeaguePlayService europeanPlay,
                        CareerForeignLeagueSimulator foreignLeagues, CareerAwardService awards,
                        BallonOrSnapshotRepository snapshots, BallonOrCompetitionPaths competitionPaths,
                        FullSeasonCreationService fullSeasons, SportingSeasonProgressService progression,
                        @Value("${coach.calendar.full-season-adoption:${COACH_CALENDAR_FULL_SEASON_ADOPTION:false}}")
                        boolean fullSeasonAdoption) {
                this.clubs = clubs;
                this.calendar = calendar;
                this.competitionJournal = competitionJournal;
                this.realClubs = realClubs;
                this.opponents = opponents;
                this.european = european;
                this.europeanPlay = europeanPlay;
                this.foreignLeagues = foreignLeagues;
                this.awards = awards;
                this.snapshots = snapshots;
                this.competitionPaths = competitionPaths;
                this.fullSeasons = fullSeasons;
                this.progression = progression;
                this.fullSeasonAdoption = fullSeasonAdoption;
        }

        @Transactional
        public InitializationResult initializePilotSeason(String ownerEmail) {

                var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Club introuvable."));

                // Si le club possède déjà une saison,
                // ne jamais réinitialiser sa carrière.
                var existing = calendar.findLatestSeason(club.getId());

                if (existing.isPresent()) {
                        return new InitializationResult(
                                        existing.get().id(),
                                        false);
                }

                if (fullSeasonAdoption) {
                        var preparation = prepareFullSeason(club, null, false).orElseThrow();
                        return createFullSeason(ownerEmail, club, preparation);
                }

                long seasonId = createSeason(
                                club.getId(),
                                club.getName(),
                                PILOT_START, selectOpponents(club.getCountry(), ThreadLocalRandom.current()));
                european.startSeason(club, seasonId, true);
                europeanPlay.advanceNeutral(ownerEmail, club.getId(), seasonId);

                return new InitializationResult(seasonId, true);
        }

        @Transactional
        public InitializationResult startNextSeason(String ownerEmail) {

                // Le verrou empêche deux requêtes concurrentes
                // de créer deux saisons différentes.
                var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Club introuvable."));

                var current = calendar.findLatestSeason(club.getId())
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.CONFLICT,
                                                "Commence d'abord ta première saison."));

                if (!calendar.isSeasonCompleted(current.id())) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "La saison actuelle n'est pas encore terminée.");
                }

                var previousOpponents = calendar.findRealOpponentIds(current.id());
                boolean fictitious = !current.format().full() && previousOpponents.isEmpty();
                var preparation = current.format().full() || fullSeasonAdoption
                                ? prepareFullSeason(club, current, fictitious)
                                : Optional.<FullSeasonCreationService.Preparation>empty();
                LocalDate nextStart = preparation.map(prepared -> prepared.plan().startsOn())
                                .orElseGet(() -> current.startsOn().plusYears(1));

                // Les anciennes ligues pilotes sans adversaires du catalogue restent nationales.
                if (previousOpponents.isEmpty()) {
                        competitionJournal.publishBallonOr(club.getId(), current.id(), current.startsOn(), nextStart);
                } else {
                        if (snapshots.find(club.getId(), current.id()).status().equals("HISTORICAL")) {
                                simulateForeignEditions(club.getId(), current);
                        } else {
                                prepareInternationalAward(club.getId(), current);
                        }
                        competitionJournal.publishInternationalBallonOr(club.getId(), current.id(), current.startsOn(), nextStart);
                }

                if (preparation.isPresent()) {
                        return createFullSeason(ownerEmail, club, preparation.orElseThrow());
                }

                var selection = fictitious ? OpponentSelection.pilot()
                                : new OpponentSelection(calendar.findLeagueName(current.id()), previousOpponents);
                long nextSeasonId = createSeason(
                                club.getId(),
                                club.getName(),
                                nextStart, selection);
                european.startSeason(club, nextSeasonId, false);
                europeanPlay.advanceNeutral(ownerEmail, club.getId(), nextSeasonId);

                return new InitializationResult(nextSeasonId, true);
        }

        private Optional<FullSeasonCreationService.Preparation> prepareFullSeason(
                        Club club, CareerCalendarRepository.SeasonIdentity previous,
                        boolean allowHistoricalContinuation) {
                try {
                        return Optional.of(fullSeasons.prepare(club, previous, allowHistoricalContinuation));
                } catch (IllegalArgumentException | IllegalStateException exception) {
                        if (allowHistoricalContinuation) return Optional.empty();
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                        "Le catalogue ou les références empêchent la création de la saison complète.", exception);
                }
        }

        private InitializationResult createFullSeason(String ownerEmail, Club club,
                        FullSeasonCreationService.Preparation preparation) {
                try {
                        return new InitializationResult(fullSeasons.create(ownerEmail, club, preparation), true);
                } catch (IllegalArgumentException | IllegalStateException exception) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                        "Impossible de générer un calendrier complet cohérent.", exception);
                }
        }

        @Transactional
        public BallonOrCompetitionPaths.View prepareSeasonAward(String ownerEmail, long seasonId) {
                var club = clubs.findByOwnerEmailForUpdate(ownerEmail).orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Club introuvable."));
                var season = calendar.findSeasonForClub(club.getId(), seasonId).orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Saison introuvable pour ce club."));
                if (!calendar.isSeasonCompleted(season.id())) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "La saison n’est pas encore terminée.");
                }
                prepareInternationalAward(club.getId(), season);
                return competitionPaths.read(club.getId(), season.id(), snapshots.find(club.getId(), season.id()));
        }

        private void prepareInternationalAward(long club, CareerCalendarRepository.SeasonIdentity season) {
                if (!snapshots.find(club, season.id()).status().equals("NOT_PREPARED")) return;
                var foreignWinners = simulateForeignEditions(club, season);
                awards.prepareInternationalBallonOr(club, season.id(), season.startsOn(),
                        season.startsOn().plusYears(1), foreignWinners);
        }

        private java.util.Map<Long, Long> simulateForeignEditions(long club, CareerCalendarRepository.SeasonIdentity season) {
                if (season.format().full()) {
                        return foreignLeagues.completeFullSeason(club, season.id(), season.startsOn().toEpochDay());
                }
                var foreignWinners = new HashMap<Long, Long>();
                for (long division : foreignLeagues.foreignDivisions(club, season.id())) {
                        var standings = foreignLeagues.simulate(club, season.id(), division, season.startsOn().toEpochDay());
                        foreignWinners.put(division, standings.getFirst().clubId());
                }
                return foreignWinners;
        }

        OpponentSelection selectOpponents(String country, Random random) {
                var countries = catalogCountries(country);
                if (countries.isEmpty()) return OpponentSelection.pilot();
                var leagues = realClubs.findEligibleFirstDivisionClubs(countries).stream().collect(Collectors.groupingBy(
                                EligibleClub::leagueId, LinkedHashMap::new, Collectors.toList()));
                return leagues.values().stream().filter(league -> league.size() >= 7).findFirst().map(league -> {
                        var ids = new ArrayList<>(league.stream().map(EligibleClub::clubId).toList());
                        Collections.shuffle(ids, random);
                        return new OpponentSelection(league.getFirst().leagueName(), List.copyOf(ids.subList(0, 7)));
                }).orElseGet(OpponentSelection::pilot);
        }

        static List<String> catalogCountries(String country) {
                return switch (country.strip().toLowerCase(Locale.ROOT)) {
                        case "france" -> List.of("france");
                        case "espagne" -> List.of("espagne", "spain");
                        case "angleterre" -> List.of("angleterre", "england");
                        case "allemagne" -> List.of("allemagne", "germany");
                        case "italie" -> List.of("italie", "italy");
                        default -> List.<String>of();
                };
        }

        record OpponentSelection(String leagueName, List<Long> clubIds) {
                static OpponentSelection pilot() {
                        return new OpponentSelection("Ligue pilote", List.of());
                }
        }

        private long createSeason(
                        long clubId,
                        String clubName,
                        LocalDate startsOn, OpponentSelection selection) {

                long seasonId = calendar.insertSeason(
                                clubId,
                                startsOn);

                long leagueId = calendar.insertCompetition(
                                seasonId,
                                "PILOT_LEAGUE",
                                selection.leagueName());

                List<Long> teamIds = new ArrayList<>();

                teamIds.add(
                                calendar.insertTeam(
                                                seasonId,
                                                clubName,
                                                true));

                if (!selection.clubIds().isEmpty()) {
                        teamIds.addAll(opponents.createTeams(seasonId, selection.clubIds()));
                } else {
                        for (String opponent : PilotOpponentCatalog.names()) {
                                teamIds.add(calendar.insertTeam(seasonId, opponent, false));
                        }
                }

                var fixtures = generator.generate(teamIds);

                // Le championnat commence le premier samedi
                // à partir de la date de début de saison.
                LocalDate firstLeagueMatchDay = startsOn.with(
                                TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));

                calendar.insertFixtures(
                                seasonId,
                                leagueId,
                                firstLeagueMatchDay,
                                fixtures);

                var leagueDays = fixtures.stream()
                                .map(fixture -> firstLeagueMatchDay.plusWeeks(
                                                fixture.round() - 1L))
                                .collect(Collectors.toSet());

                var quarterFinals = new NationalCupDraw().draw(
                                teamIds,
                                firstLeagueMatchDay.plusWeeks(3),
                                firstLeagueMatchDay.plusWeeks(4),
                                leagueDays,
                                ThreadLocalRandom.current());

                long cupId = calendar.insertCompetition(
                                seasonId,
                                "NATIONAL_CUP",
                                "Coupe nationale");

                for (var quarter : quarterFinals) {
                        calendar.insertNationalCupFixture(
                                        seasonId,
                                        cupId,
                                        1,
                                        quarter.slot(),
                                        quarter.scheduledOn(),
                                        quarter.homeTeamId(),
                                        quarter.awayTeamId());
                }

                return seasonId;
        }

        @Transactional(readOnly = true)
        public Optional<CareerMatch> findNextMatch(String ownerEmail) {
                return findCurrentSeason(ownerEmail).flatMap(progression::nextPlayerMatch);
        }

        boolean championsLeagueEnabled() {
                return european.enabled();
        }

        boolean europaLeagueEnabled() {
                return european.europaEnabled();
        }

        @Transactional(readOnly = true)
        public Optional<ChampionsLeaguePlayService.View> findChampionsLeague(String ownerEmail, Long seasonId) {
                return findEuropeanSeason(ownerEmail, seasonId).flatMap(season -> europeanPlay.find(season.id()));
        }

        @Transactional(readOnly = true)
        public Optional<ChampionsLeaguePlayService.EuropaView> findEuropaLeague(String ownerEmail, Long seasonId) {
                return findEuropeanSeason(ownerEmail, seasonId).flatMap(season -> europeanPlay.findEuropa(season.id()));
        }

        private Optional<CareerCalendarRepository.SeasonIdentity> findEuropeanSeason(String ownerEmail, Long seasonId) {
                if (seasonId == null) {
                        return findCurrentSeason(ownerEmail);
                }
                var club = clubs.findByOwner_Email(ownerEmail)
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club introuvable."));
                return calendar.findSeasonForClub(club.getId(), seasonId);
        }

        @Transactional(readOnly = true)
        public List<CareerMatch> findLeagueMatches(String ownerEmail) {
                return findCurrentSeason(ownerEmail)
                                .map(season -> calendar.findLeagueMatches(season.id()))
                                .orElseGet(List::of);
        }

        public List<CareerMatch> findNationalCupMatches(String ownerEmail) {
                return findCurrentSeason(ownerEmail)
                                .map(season -> calendar.findNationalCupMatches(season.id()))
                                .orElseGet(List::of);
        }

        @Transactional(readOnly = true)
        public List<CareerMatch> findMatchesInMonth(
                        String ownerEmail,
                        YearMonth month) {

                return findCurrentSeason(ownerEmail)
                                .map(season -> calendar.findPlayerMatchesInMonth(
                                                season.id(), month))
                                .orElseGet(List::of);
        }

        @Transactional(readOnly = true)
        public List<CareerLeagueStanding> findPilotLeagueStandings(
                        String ownerEmail) {

                return findCurrentSeason(ownerEmail)
                                .map(season -> calendar.findPilotLeagueStandings(season.id()))
                                .orElseGet(List::of);
        }

        @Transactional(readOnly = true)
        public Optional<SeasonOverview> findPilotSeason(String ownerEmail) {
                return findCurrentSeason(ownerEmail)
                                .map(season -> {
                                        var match = progression.nextPlayerMatch(season).orElse(null);
                                        boolean completed = calendar.isSeasonCompleted(season.id());
                                        boolean playerMatchScheduled = match != null || season.format().full() && !completed
                                                        && calendar.findFirstPlayerMatch(season.id()).isPresent();
                                        return new SeasonOverview(season.id(), season.format().name(), season.startsOn(),
                                                        match, completed, playerMatchScheduled);
                                });
        }

        private Optional<CareerCalendarRepository.SeasonIdentity> findCurrentSeason(String ownerEmail) {

                var club = clubs.findByOwner_Email(ownerEmail)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Club introuvable."));

                return calendar.findLatestSeason(club.getId());
        }

        public record InitializationResult(long seasonId, boolean created) {
        }

        public record SeasonOverview(
                        long seasonId,
                        String sportingFormat,
                        LocalDate startsOn,
                        CareerMatch nextMatch,
                        boolean completed,
                        boolean playerMatchScheduled) {
        }

}
