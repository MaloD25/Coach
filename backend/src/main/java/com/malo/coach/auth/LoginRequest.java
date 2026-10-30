
package com.malo.coach.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(

        @NotBlank(message = "L'email est obligatoire")
        @Email(message = "L'adresse email est invalide")
        String email,

        @NotBlank(message = "Le mot de passe est obligatoire")
        String password

) {
}
