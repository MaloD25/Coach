package com.malo.coach.club;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;

@Embeddable
public record KitPalette(
        @NotBlank @Pattern(regexp = HEX) @Column(name = "primary_color", nullable = false, length = 7)
        String primaryColor,
        @NotBlank @Pattern(regexp = HEX) @Column(name = "secondary_color", nullable = false, length = 7)
        String secondaryColor,
        @NotBlank @Pattern(regexp = HEX) @Column(name = "detail_color", nullable = false, length = 7)
        String detailColor) {

    private static final String HEX = "^#[0-9A-Fa-f]{6}$";

    KitPalette normalized() {
        return new KitPalette(primaryColor.toUpperCase(Locale.ROOT),
                secondaryColor.toUpperCase(Locale.ROOT), detailColor.toUpperCase(Locale.ROOT));
    }
}
