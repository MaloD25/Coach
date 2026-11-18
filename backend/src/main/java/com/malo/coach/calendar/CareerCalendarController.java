package com.malo.coach.calendar;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
    public ResponseEntity<CareerNextMatch> getNextMatch(Authentication authentication) {
        return seasons.findNextMatch(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}