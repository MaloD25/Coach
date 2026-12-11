package com.malo.coach.club;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Locale;
import java.util.Set;

@Embeddable
public record LogoPalette(
        @NotBlank @Pattern(regexp = KitPalette.HEX) @Column(name = "logo_primary_color", length = 7)
        String primaryColor,
        @NotBlank @Pattern(regexp = KitPalette.HEX) @Column(name = "logo_secondary_color", length = 7)
        String secondaryColor,
        @NotBlank @Pattern(regexp = KitPalette.HEX) @Column(name = "logo_detail_color", length = 7)
        String detailColor) {

    private static final Set<String> ORIGINAL_LOGOS = Set.of("lion", "montagne", "tour");
    private static final Set<String> RECOLORABLE_LOGOS = Set.of(
            "lion-royal", "burger", "dragon", "eagle", "flip-flop", "hk", "kingfisher", "v", "wolf");

    static boolean isCompatible(String logoId, LogoPalette palette) {
        if (logoId == null) {
            return false;
        }
        return palette == null ? ORIGINAL_LOGOS.contains(logoId) : RECOLORABLE_LOGOS.contains(logoId);
    }

    public static LogoPalette fromStored(String primary, String secondary, String detail) {
        return primary == null ? null : new LogoPalette(primary, secondary, detail);
    }

    LogoPalette normalized() {
        return new LogoPalette(primaryColor.toUpperCase(Locale.ROOT),
                secondaryColor.toUpperCase(Locale.ROOT), detailColor.toUpperCase(Locale.ROOT));
    }
}
