
package com.malo.coach.club;

import java.security.Principal;
import java.util.List;

import com.malo.coach.club.ClubLineupRepository.LineupSlot;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/clubs/me/lineup")
public class ClubLineupController {

    private final ClubLineupService lineupService;

    public ClubLineupController(ClubLineupService lineupService) {
        this.lineupService = lineupService;
    }

    @GetMapping
    public List<LineupSlot> getLineup(Principal principal) {

        try {
            return lineupService.getOrInitializeMyLineup(
                    principal.getName());

        } catch (ClubLineupNotFoundException exception) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    exception.getMessage());

        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    exception.getMessage());
        }
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveLineup(
            @RequestBody List<LineupSlot> slots,
            Principal principal) {

        try {
            lineupService.saveMyLineup(
                    principal.getName(),
                    slots);

        } catch (ClubLineupNotFoundException exception) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    exception.getMessage());

        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    exception.getMessage());

        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    exception.getMessage());
        }
    }
}
