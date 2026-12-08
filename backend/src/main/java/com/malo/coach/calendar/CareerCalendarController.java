package com.malo.coach.calendar;

import java.time.YearMonth;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import java.security.Principal;

import org.springframework.web.bind.annotation.PathVariable;

@RestController
@RequestMapping("/api/clubs/me/calendar")
public class CareerCalendarController {
    private final CareerMatchSimulationService simulationService;
    private final CareerSeasonService seasons;
    private final SportingSeasonProgressService progression;
    private final PostMatchSportingProgress postMatchProgress;

    public CareerCalendarController(CareerSeasonService seasons, CareerMatchSimulationService simulationService,
            SportingSeasonProgressService progression, PostMatchSportingProgress postMatchProgress) {
        this.seasons = seasons;
        this.simulationService = simulationService;
        this.progression = progression;
        this.postMatchProgress = postMatchProgress;
    }

    @GetMapping("/seasons/{seasonId}/progress")
    public SportingSeasonProgressService.Boundary getProgress(@PathVariable("seasonId") long seasonId, Principal principal) {
        return progression.boundary(principal.getName(), seasonId);
    }

    @PostMapping("/seasons/{seasonId}/progress")
    public SportingSeasonProgressService.Progress advance(@PathVariable("seasonId") long seasonId,
            @RequestParam("competitionId") long competitionId, @RequestParam("round") int round, Principal principal) {
        return progression.advanceExpected(principal.getName(), seasonId, competitionId, round);
    }

    @PostMapping("/season")
    public ResponseEntity<CareerSeasonService.InitializationResult> initializeSeason(
            Authentication authentication) {
        var result = seasons.initializePilotSeason(authentication.getName());
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;

        return ResponseEntity.status(status).body(result);
    }

    @PostMapping("/season/next")
    public ResponseEntity<CareerSeasonService.InitializationResult> startNextSeason(Authentication authentication) {

        var result = seasons.startNextSeason(
                authentication.getName());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(result);
    }

    @GetMapping("/season")
    public ResponseEntity<CareerSeasonService.SeasonOverview> getSeason(
            Authentication authentication) {
        return seasons.findPilotSeason(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/next-match")
    public ResponseEntity<CareerMatch> getNextMatch(Authentication authentication) {
        return seasons.findNextMatch(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/matches")
    public List<CareerMatch> getMatches(
            @RequestParam("month") String month,
            Authentication authentication) {
        if (!month.matches("[0-9]{4}-(0[1-9]|1[0-2])") || month.startsWith("0000-")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Le mois doit respecter le format AAAA-MM.");
        }

        return seasons.findMatchesInMonth(authentication.getName(), YearMonth.parse(month));
    }

    @GetMapping("/league-matches")
    public List<CareerMatch> getLeagueMatches(Authentication authentication) {
        return seasons.findLeagueMatches(authentication.getName());
    }

    @GetMapping("/national-cup")
    public List<CareerMatch> getNationalCup(Authentication authentication) {
        return seasons.findNationalCupMatches(authentication.getName());
    }

    @GetMapping("/features")
    public CalendarFeatures features() {
        return new CalendarFeatures(seasons.championsLeagueEnabled(), seasons.europaLeagueEnabled());
    }

    public record CalendarFeatures(boolean championsLeagueEnabled, boolean europaLeagueEnabled) {}

    @GetMapping("/europa-league")
    public ResponseEntity<ChampionsLeaguePlayService.EuropaView> findEuropaLeague(
            Principal principal, @RequestParam(required = false) Long seasonId) {
        return ResponseEntity.of(seasons.findEuropaLeague(principal.getName(), seasonId));
    }

    @GetMapping("/champions-league")
    public ResponseEntity<ChampionsLeaguePlayService.View> findChampionsLeague(
            Principal principal, @RequestParam(required = false) Long seasonId) {
        return ResponseEntity.of(seasons.findChampionsLeague(principal.getName(), seasonId));
    }

    @GetMapping("/standings")
    public List<CareerLeagueStanding> getStandings(Authentication authentication) {
        return seasons.findPilotLeagueStandings(authentication.getName());
    }

    @PostMapping("/matches/{matchId}/play")
    public CareerMatchSimulationService.MatchResult playMatch(
            @PathVariable("matchId") long matchId,
            Principal principal) {
        try {
            var result = simulationService.playMatch(principal.getName(), matchId);
            postMatchProgress.advance(principal.getName(), matchId);
            return result;
        } catch (CareerMatchSimulationService.MatchNotFoundException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage());
        } catch (CareerMatchSimulationService.MatchNotPlayableException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
    }
}
