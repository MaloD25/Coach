
package com.malo.coach.auth;

public record RegisterResponse(
        Long id,
        String username,
        String email
) {
}
