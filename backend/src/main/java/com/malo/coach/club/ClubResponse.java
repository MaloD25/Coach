
package com.malo.coach.club;

public record ClubResponse(
        Long id,
        String name,
        String stadiumName,
        String city,
        String country,
        long balance
) {

    public static ClubResponse from(Club club) {
        return new ClubResponse(
                club.getId(),
                club.getName(),
                club.getStadiumName(),
                club.getCity(),
                club.getCountry(),
                club.getBalance()
        );
    }
}
