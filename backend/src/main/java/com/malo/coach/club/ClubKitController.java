package com.malo.coach.club;

import com.malo.coach.club.ClubKitService.KitCollection;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/clubs/me/kits")
public class ClubKitController {
    private final ClubKitService kits;

    ClubKitController(ClubKitService kits) {
        this.kits = kits;
    }

    @GetMapping("/catalog")
    public List<KitCatalog.Model> catalog() {
        return KitCatalog.models();
    }

    @GetMapping
    public KitCollection get(Authentication authentication) {
        return kits.get(authentication.getName());
    }

    @PostMapping("/purchases")
    public KitCollection buy(@Valid @RequestBody PurchaseRequest request, Authentication authentication) {
        return kits.buy(authentication.getName(), request.modelId(), request.palette());
    }

    @PutMapping("/active")
    public KitCollection activate(@Valid @RequestBody ActivationRequest request, Authentication authentication) {
        return kits.activate(authentication.getName(), request.modelId());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> kitError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(error.getBody());
    }

    public record PurchaseRequest(@NotBlank @Size(max = 100) String modelId, @NotNull @Valid KitPalette palette) {
    }

    public record ActivationRequest(@NotBlank @Size(max = 100) String modelId) {
    }
}
