package com.malo.coach.calendar;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;

import com.malo.coach.club.ClubRepository;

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
        private final LeagueScheduleGenerator generator = new LeagueScheduleGenerator();

        public CareerSeasonService(
                        ClubRepository clubs,
                        CareerCalendarRepository calendar,
                        CareerCompetitionJournal competitionJournal) {
                this.clubs = clubs;
                this.calendar = calendar;
                this.competitionJournal = competitionJournal;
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

                long seasonId = createSeason(
                                club.getId(),
                                club.getName(),
                                PILOT_START);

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

                LocalDate nextStart = current.startsOn().plusYears(1);

                long nextSeasonId = createSeason(
                                club.getId(),
                                club.getName(),
                                nextStart);

                competitionJournal.publishBallonOr(club.getId(), current.id(), current.startsOn(), nextStart);
                return new InitializationResult(nextSeasonId, true);
        }

        private long createSeason(
                        long clubId,
                        String clubName,
                        LocalDate startsOn) {

                long seasonId = calendar.insertSeason(
                                clubId,
                                startsOn);

                long leagueId = calendar.insertCompetition(
                                seasonId,
                                "PILOT_LEAGUE",
                                "Ligue pilote");

                List<Long> teamIds = new ArrayList<>();

                teamIds.add(
                                calendar.insertTeam(
                                                seasonId,
                                                clubName,
                                                true));

                for (String opponent : PilotOpponentCatalog.names()) {
                        teamIds.add(
                                        calendar.insertTeam(
                                                        seasonId,
                                                        opponent,
                                                        false));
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
                return findCurrentSeason(ownerEmail)
                                .flatMap(season -> calendar.findFirstPlayerMatch(season.id()));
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
                                .map(season -> new SeasonOverview(
                                                season.startsOn(),
                                                calendar.findFirstPlayerMatch(season.id())
                                                                .orElse(null),
                                                calendar.isSeasonCompleted(season.id())));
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
                        LocalDate startsOn,
                        CareerMatch nextMatch,
                        boolean completed) {
        }

}