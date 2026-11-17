package com.malo.coach.pack;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PackAvailabilityController {

    private final PackAvailabilityService service;

    public PackAvailabilityController(PackAvailabilityService service) {
        this.service = service;
    }

    @GetMapping("/api/clubs/me/packs/availability")
    public ResponseEntity<PackAvailability> getAvailability(Authentication authentication) {
        return service.getAvailability(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}