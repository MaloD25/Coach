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

@RestController
@RequestMapping("/api/clubs/me/calendar")
public class CareerCalendarController {

    private final CareerSeasonService seasons;

    public CareerCalendarController(CareerSeasonService seasons) {
        this.seasons = seasons;
    }

    @PostMapping("/season")
    public ResponseEntity<CareerSeasonService.InitializationResult> initializeSeason(
            Authentication authentication) {
        var result = seasons.initializePilotSeason(authentication.getName());
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;

        return ResponseEntity.status(status).body(result);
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
}