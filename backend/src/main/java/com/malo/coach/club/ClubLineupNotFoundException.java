
package com.malo.coach.club;

public class ClubLineupNotFoundException extends IllegalArgumentException {

    public ClubLineupNotFoundException() {
        super("Club introuvable.");
    }
}
