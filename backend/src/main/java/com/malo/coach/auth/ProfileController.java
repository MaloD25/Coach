package com.malo.coach.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/profile")
class ProfileController {

    private final ProfileService profiles;

    ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    ProfileService.Account account(@AuthenticationPrincipal SessionAccount owner) {
        return profiles.account(owner);
    }

    @PutMapping("/username")
    ProfileService.Account rename(@AuthenticationPrincipal SessionAccount owner, @Valid @RequestBody Rename request) {
        return profiles.rename(owner, request.username());
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@AuthenticationPrincipal SessionAccount owner, @Valid @RequestBody ChangePassword command,
            HttpServletRequest request, HttpServletResponse response) {
        profiles.changePassword(owner, command.currentPassword(), command.newPassword());
        new SecurityContextLogoutHandler().logout(request, response, null);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal SessionAccount owner, @Valid @RequestBody DeleteAccount command,
            HttpServletRequest request, HttpServletResponse response) {
        if (!command.confirmed().isBoolean() || !command.confirmed().booleanValue()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La suppression doit être confirmée.");
        }
        profiles.delete(owner, command.currentPassword());
        new SecurityContextLogoutHandler().logout(request, response, null);
    }

    @GetMapping("/preferences")
    ProfileService.Preferences preferences(@AuthenticationPrincipal SessionAccount owner) {
        return profiles.preferences(owner);
    }

    @PutMapping("/preferences")
    ProfileService.Preferences updatePreferences(@AuthenticationPrincipal SessionAccount owner,
            @Valid @RequestBody UpdatePreferences request) {
        if (!request.matchSpeed().isIntegralNumber() || !request.matchSpeed().canConvertToInt()) {
            throw invalidSpeed();
        }
        int speed = request.matchSpeed().intValue();
        if (speed != 1 && speed != 2 && speed != 4) throw invalidSpeed();
        return profiles.updatePreferences(owner, new ProfileService.Preferences(speed, booleanValue(request.ballonOrAnimation()),
                booleanValue(request.reducedMotion()), booleanValue(request.confirmQuickSimulation()),
                booleanValue(request.packNotifications())));
    }

    private static ResponseStatusException invalidSpeed() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "La vitesse doit valoir 1, 2 ou 4.");
    }

    private static boolean booleanValue(JsonNode value) {
        if (!value.isBoolean()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Les préférences d’activation doivent être booléennes.");
        }
        return value.booleanValue();
    }

    record Rename(@NotBlank @Size(min = RegisterRequest.USERNAME_MIN, max = RegisterRequest.USERNAME_MAX)
            String username) {}

    record ChangePassword(@NotBlank String currentPassword, @NotBlank @Size(min = 8) String newPassword) {}

    record DeleteAccount(@NotBlank String currentPassword, @NotNull JsonNode confirmed) {}

    record UpdatePreferences(@NotNull JsonNode matchSpeed, @NotNull JsonNode ballonOrAnimation,
            @NotNull JsonNode reducedMotion, @NotNull JsonNode confirmQuickSimulation, @NotNull JsonNode packNotifications) {}
}
