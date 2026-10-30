package com.malo.coach.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import jakarta.servlet.http.HttpSession;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.junit.jupiter.api.BeforeEach;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @Test
    void shouldRejectLoginWithoutCsrfToken() throws Exception {

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "email": "coachtest@example.com",
                            "password": "TestCoach123!"
                        }
                        """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(authService);
    }

    @Test
    void shouldRejectUnauthenticatedUserOnMe() throws Exception {

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(authService);
    }

    @Test
    @WithMockUser(username = "coachtest@example.com")
    void shouldAllowAuthenticatedUserOnMe() throws Exception {

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(content().string("coachtest@example.com"));

        verifyNoInteractions(authService);
    }

    @Test
    void shouldKeepUserAuthenticatedAcrossRequests() throws Exception {

        User user = new User(
                "CoachTest",
                "coachtest@example.com",
                "hashedPassword");

        when(authService.login(any(LoginRequest.class)))
                .thenReturn(user);

        // Première requête : connexion
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "email": "coachtest@example.com",
                            "password": "TestCoach123!"
                        }
                        """))
                .andExpect(status().isOk())
                .andReturn();

        // Récupération de la session créée
        HttpSession session = loginResult.getRequest().getSession(false);

        org.junit.jupiter.api.Assertions.assertNotNull(session);

        // Deuxième requête : accès au compte avec la même session
        mockMvc.perform(get("/api/auth/me")
                .session((MockHttpSession) session))
                .andExpect(status().isOk())
                .andExpect(content().string("coachtest@example.com"));
    }

    @Test
    void shouldInvalidateSessionOnLogout() throws Exception {

        User user = new User(
                "CoachTest",
                "coachtest@example.com",
                "hashedPassword");

        when(authService.login(any(LoginRequest.class)))
                .thenReturn(user);

        // 1. Connexion
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "email": "coachtest@example.com",
                            "password": "TestCoach123!"
                        }
                        """))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        assertNotNull(session);

        // 2. Vérification de l'authentification
        mockMvc.perform(get("/api/auth/me")
                .session(session))
                .andExpect(status().isOk());

        // 3. Déconnexion
        mockMvc.perform(post("/api/auth/logout")
                .session(session)
                .with(csrf()))
                .andExpect(status().isNoContent());

        // 4. Vérification de l'invalidation de session
        assertTrue(session.isInvalid());
    }

    @BeforeEach
    void setUpSecurityContext() {
        SecurityContextHolder.clearContext();
    }

}