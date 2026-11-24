package com.malo.coach.calendar;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import com.malo.coach.club.ClubRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CareerSeasonService {

        private static final LocalDate PILOT_START = LocalDate.of(2026, 8, 15);

        private static final List<String> PILOT_OPPONENTS = List.of(
                        "FC Montferrand",
                        "AS Lormont",
                        "Stade Belval",
                        "AC Rivière",
                        "FC Valmont",
                        "US Port-Saint",
                        "Union Nord");

        private final ClubRepository clubs;
        private final CareerCalendarRepository calendar;
        private final LeagueScheduleGenerator generator = new LeagueScheduleGenerator();

        public CareerSeasonService(
                        ClubRepository clubs,
                        CareerCalendarRepository calendar) {
                this.clubs = clubs;
                this.calendar = calendar;
        }

        @Transactional
        public InitializationResult initializePilotSeason(String ownerEmail) {
                var club = clubs.findByOwnerEmailForUpdate(ownerEmail)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "Club introuvable."));

                var existingSeasonId = calendar.findSeasonId(club.getId(), PILOT_START);

                if (existingSeasonId.isPresent()) {
                        return new InitializationResult(existingSeasonId.get(), false);
                }

                long seasonId = calendar.insertSeason(club.getId(), PILOT_START);
                long competitionId = calendar.insertCompetition(
                                seasonId, "PILOT_LEAGUE", "Ligue pilote");

                List<Long> teamIds = new ArrayList<>();
                teamIds.add(calendar.insertTeam(seasonId, club.getName(), true));

                for (String opponent : PILOT_OPPONENTS) {
                        teamIds.add(calendar.insertTeam(seasonId, opponent, false));
                }

                var fixtures = generator.generate(teamIds);
                calendar.insertFixtures(seasonId, competitionId, PILOT_START, fixtures);

                var leagueDays = fixtures.stream()
                                .map(fixture -> PILOT_START.plusWeeks(fixture.round() - 1L))
                                .collect(Collectors.toSet());

                var quarterFinals = new NationalCupDraw().draw(
                                teamIds,
                                PILOT_START.plusWeeks(3),
                                PILOT_START.plusWeeks(4),
                                leagueDays,
                                ThreadLocalRandom.current());

                long cupId = calendar.insertCompetition(seasonId, "NATIONAL_CUP", "Coupe nationale");
                for (var quarter : quarterFinals) {
                        calendar.insertNationalCupFixture(
                                        seasonId, cupId, 1, quarter.slot(), quarter.scheduledOn(),
                                        quarter.homeTeamId(), quarter.awayTeamId());
                }

                return new InitializationResult(seasonId, true);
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
        public Optional<SeasonOverview> findPilotSeason(
                        String ownerEmail) {

                return findCurrentSeason(ownerEmail)
                                .map(season -> new SeasonOverview(
                                                season.startsOn(),
                                                calendar.findFirstPlayerMatch(season.id())
                                                                .orElse(null)));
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

        public record SeasonOverview(LocalDate startsOn, CareerMatch nextMatch) {
        }
}