
package com.malo.coach.club;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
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
        String logoId,

        @NotBlank
        String homeKitId,

        @NotBlank
        @Pattern(
                regexp = KitPalette.HEX,
                message = "Couleur principale invalide"
        )
        String primaryColor,

        @NotBlank
        @Pattern(
                regexp = KitPalette.HEX,
                message = "Couleur secondaire invalide"
        )
        String secondaryColor,

        @NotBlank
        @Pattern(
                regexp = KitPalette.HEX,
                message = "Couleur de detail invalide"
        )
        String detailColor,

        EuropeanChoice europeanChoice,
        @Valid LogoPalette logoPalette

) {
    @AssertTrue(message = "Modèle de maillot de départ inconnu")
    public boolean isStarterKitValid() {
        return KitCatalog.isStarter(homeKitId);
    }

    @AssertTrue(message = "Logo inconnu ou palette incompatible avec le logo")
    public boolean isLogoCustomizationValid() {
        return LogoPalette.isCompatible(logoId, logoPalette);
    }

    public CreateClubRequest(String name, String stadiumName, String city, String country, String supportersName,
                             String logoId, String homeKitId, String primaryColor, String secondaryColor,
                             String detailColor, EuropeanChoice europeanChoice) {
        this(name, stadiumName, city, country, supportersName, logoId, homeKitId, primaryColor, secondaryColor,
                detailColor, europeanChoice, null);
    }

    public CreateClubRequest(String name, String stadiumName, String city, String country, String supportersName,
                             String logoId, String homeKitId, String primaryColor, String secondaryColor,
                             String detailColor) {
        this(name, stadiumName, city, country, supportersName, logoId, homeKitId, primaryColor, secondaryColor,
                detailColor, null);
    }
}
