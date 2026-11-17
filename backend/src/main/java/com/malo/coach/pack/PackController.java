package com.malo.coach.pack;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PackController {

    private final PackAvailabilityService availability;
    private final PackOpeningService openings;

    public PackController(PackAvailabilityService availability, PackOpeningService openings) {
        this.availability = availability;
        this.openings = openings;
    }

    @GetMapping("/api/clubs/me/packs/availability")
    public ResponseEntity<PackAvailabilityService.Status> getAvailability(
            Authentication authentication) {
        return availability.getAvailability(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/api/clubs/me/packs/{packNumber}/open")
    public PackOpeningService.Result open(
            @PathVariable("packNumber") long packNumber, Authentication authentication) {
        return openings.open(authentication.getName(), packNumber);
    }

    @GetMapping("/api/clubs/me/packs/{packNumber}")
    public PackOpeningService.Result getOpening(
            @PathVariable("packNumber") long packNumber, Authentication authentication) {
        return openings.getOpening(authentication.getName(), packNumber);
    }
}