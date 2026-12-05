
package com.malo.coach.club;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateClubRequest(

        @NotBlank
        @Size(max = 100)
        String name,

        @NotBlank
        @Size(max = 100)
        String stadiumName,

        @NotBlank
        @Size(max = 100)
        String city,

        @NotBlank
        @Size(max = 100)
        String country,

        @Size(max = 100)
        String supportersName,

        @NotBlank
        @Pattern(
                regexp = "lion|montagne|tour",
                message = "Logo inconnu"
        )
        String logoId,

        @NotBlank
        @Pattern(
                regexp = "classique",
                message = "Modele de maillot inconnu"
        )
        String homeKitId,

        @NotBlank
        @Pattern(
                regexp = "^#[0-9A-Fa-f]{6}$",
                message = "Couleur principale invalide"
        )
        String primaryColor,

        @NotBlank
        @Pattern(
                regexp = "^#[0-9A-Fa-f]{6}$",
                message = "Couleur secondaire invalide"
        )
        String secondaryColor,

        @NotBlank
        @Pattern(
                regexp = "^#[0-9A-Fa-f]{6}$",
                message = "Couleur de detail invalide"
        )
        String detailColor,

        EuropeanChoice europeanChoice

) {
    public CreateClubRequest(String name, String stadiumName, String city, String country, String supportersName,
                             String logoId, String homeKitId, String primaryColor, String secondaryColor,
                             String detailColor) {
        this(name, stadiumName, city, country, supportersName, logoId, homeKitId, primaryColor, secondaryColor,
                detailColor, null);
    }
}
