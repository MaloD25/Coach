
package com.malo.coach.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

    @NotBlank(message = "Le pseudo est obligatoire")
    @Size(min = RegisterRequest.USERNAME_MIN, max = RegisterRequest.USERNAME_MAX,
            message = "Le pseudo doit contenir entre 3 et 50 caractères")
    String username,

    @NotBlank(message = "L'email est obligatoire")
    @Email(message = "L'adresse email est invalide")
    String email,

    @NotBlank(message = "Le mot de passe est obligatoire")
    @Size(min = 8, message = "Le mot de passe doit contenir au moins 8 caractères")
    String password

) {
    static final int USERNAME_MIN = 3;
    static final int USERNAME_MAX = 50;
}
