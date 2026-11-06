package com.malo.coach.club;

public class ClubAlreadyExistsException extends RuntimeException {

    public ClubAlreadyExistsException() {
        super("Un club existe déjà pour cet utilisateur.");
    }
}