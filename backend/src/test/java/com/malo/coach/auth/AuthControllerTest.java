
package com.malo.coach.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.junit.jupiter.api.AfterEach;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthControllerTest {

    private MockMvc mockMvc;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);

        AuthController controller = new AuthController(authService);

        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setControllerAdvice(new AuthExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ========================================
    // TESTS D'INSCRIPTION
    // ========================================

    @Test
    void shouldReturn201WhenRegistrationSucceeds() throws Exception {
        User user = new User(
                "CoachTest",
                "coachtest@example.com",
                "hashedPassword");

        when(authService.register(any(RegisterRequest.class)))
                .thenReturn(user);

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "username": "CoachTest",
                            "email": "coachtest@example.com",
                            "password": "TestCoach123!"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("CoachTest"))
                .andExpect(jsonPath("$.email").value("coachtest@example.com"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void shouldReturn409WhenEmailAlreadyExists() throws Exception {
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new IllegalArgumentException(
                        "Cette adresse email est déjà utilisée"));

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "username": "CoachTest",
                            "email": "coachtest@example.com",
                            "password": "TestCoach123!"
                        }
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error")
                        .value("Cette adresse email est déjà utilisée"));
    }

    @Test
    void shouldReturn400WhenPasswordIsTooShort() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "username": "CoachTest",
                            "email": "coachtest@example.com",
                            "password": "123"
                        }
                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    // ========================================
    // TESTS DE CONNEXION
    // ========================================

    @Test
    void shouldReturn200WhenLoginSucceeds() throws Exception {
        User user = new User(
                "CoachTest",
                "coachtest@example.com",
                "hashedPassword");

        when(authService.login(any(LoginRequest.class)))
                .thenReturn(user);

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "email": "coachtest@example.com",
                            "password": "TestCoach123!"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("CoachTest"))
                .andExpect(jsonPath("$.email").value("coachtest@example.com"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void shouldReturn401WhenCredentialsAreInvalid() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "email": "coachtest@example.com",
                            "password": "MauvaisMotDePasse"
                        }
                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error")
                        .value("Email ou mot de passe incorrect"));
    }

    @Test
    void shouldReturn400WhenLoginEmailIsInvalid() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "email": "email-invalide",
                            "password": "TestCoach123!"
                        }
                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }
}
