package com.malo.coach.catalog.organization;

import java.util.Map;
import java.util.regex.Pattern;

public final class ClubLogoReference {
    private static final Pattern TEAM_ID = Pattern.compile("[1-9][0-9]{0,9}");
    // Historical club keys from scripts/catalog/organization-identities.csv.
    private static final Map<String, Long> WIKIDATA_IDS = Map.of(
            "Q50602", 50L, "Q15789", 157L, "Q8682", 541L);

    private ClubLogoReference() {}

    public static Long from(RealClub club) {
        return club == null ? null : from(club.getSource(), club.getSourceClubId());
    }

    public static Long from(String source, String sourceId) {
        if ("wikidata".equals(source) && sourceId != null) {
            return WIKIDATA_IDS.get(sourceId);
        }
        return "api-football".equals(source) && isValid(sourceId) ? Long.valueOf(sourceId) : null;
    }

    static boolean isValid(String value) {
        return value != null && TEAM_ID.matcher(value).matches();
    }
}
