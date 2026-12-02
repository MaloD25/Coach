package com.malo.coach.club;

import com.malo.coach.club.ClubStadiumService.StadiumResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/clubs/me/stadium")
public class ClubStadiumController {
    private final ClubStadiumService stadiums;

    public ClubStadiumController(ClubStadiumService stadiums) {
        this.stadiums = stadiums;
    }

    @GetMapping("/catalog")
    public List<StadiumCatalog.Level> catalog() {
        return StadiumCatalog.levels();
    }

    @GetMapping
    public StadiumResponse get(Authentication authentication) {
        return stadiums.get(authentication.getName());
    }

    @PostMapping("/upgrades")
    public StadiumResponse buyUpgrade(@RequestBody UpgradeRequest request, Authentication authentication) {
        JsonNode target = request.targetLevel();
        if (target == null || !target.isIntegralNumber() || !target.canConvertToInt()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le niveau cible doit être un entier.");
        }
        return stadiums.buyUpgrade(authentication.getName(), target.intValue());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> stadiumError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(error.getBody());
    }

    public record UpgradeRequest(JsonNode targetLevel) {
    }
}
