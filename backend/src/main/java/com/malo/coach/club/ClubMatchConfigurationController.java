
package com.malo.coach.club;

import java.security.Principal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clubs/me/match-configuration")
public class ClubMatchConfigurationController {

    private final ClubMatchConfigurationService service;

    public ClubMatchConfigurationController(
            ClubMatchConfigurationService service) {

        this.service = service;
    }

    @GetMapping
    public ClubMatchConfigurationService.MatchConfiguration get(
            Principal principal) {

        return service.getConfiguration(principal.getName());
    }

    @PutMapping
    public ClubMatchConfigurationService.MatchConfiguration update(
            @RequestBody
            ClubMatchConfigurationService.MatchConfiguration request,
            Principal principal) {

        return service.updateConfiguration(
                principal.getName(),
                request);
    }
}
