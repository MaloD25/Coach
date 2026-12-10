
package com.malo.coach.club;

public record ClubResponse(

        Long id,
        String name,
        String stadiumName,
        String city,
        String country,
        String supportersName,
        String logoId,
        LogoPalette logoPalette,
        String homeKitId,
        String primaryColor,
        String secondaryColor,
        String detailColor,
        long balance,
        long supportersCount,
        int stadiumLevel

) {

    public static ClubResponse from(Club club) {

        return new ClubResponse(
                club.getId(),
                club.getName(),
                club.getStadiumName(),
                club.getCity(),
                club.getCountry(),
                club.getSupportersName(),
                club.getLogoId(),
                club.getLogoPalette(),
                club.getHomeKitId(),
                club.getPrimaryColor(),
                club.getSecondaryColor(),
                club.getDetailColor(),
                club.getBalance(),
                club.getSupportersCount(),
                club.getStadiumLevel()
        );
    }
}
