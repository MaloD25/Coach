
package com.malo.coach.club;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clubs")
public class ClubController {

    private final ClubService clubService;

    public ClubController(ClubService clubService) {
        this.clubService = clubService;
    }

    @PostMapping
    public ResponseEntity<ClubResponse> createClub(
            @Valid @RequestBody CreateClubRequest request,
            Authentication authentication) {

        Club club = clubService.createClub(
                authentication.getName(),
                request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ClubResponse.from(club));

    }

    @GetMapping("/me")
    public ResponseEntity<ClubResponse> getMyClub(
            Authentication authentication) {

        return clubService.getMyClub(authentication.getName())
                .map(club -> ResponseEntity.ok(ClubResponse.from(club)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/me/squad")
    public ResponseEntity<List<SquadPlayerResponse>> getMySquad(
            Authentication authentication) {
        return clubService.getMySquad(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
