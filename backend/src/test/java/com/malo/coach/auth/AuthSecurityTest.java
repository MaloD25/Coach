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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import jakarta.servlet.http.HttpSession;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.junit.jupiter.api.BeforeEach;
import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.junit.jupiter.api.AfterEach;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserRepository users;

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
        when(users.existsByIdAndSessionVersion(nullable(Long.class), anyLong())).thenReturn(true);
    }

    @AfterEach
    void tearDownSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldChangeSessionIdAfterLogin() throws Exception {

        User user = new User(
                "CoachTest",
                "coachtest@example.com",
                "hashedPassword");

        when(authService.login(any(LoginRequest.class)))
                .thenReturn(user);

        // Simuler une session existante avant connexion
        MockHttpSession session = new MockHttpSession();
        String oldSessionId = session.getId();

        // Connexion avec cette session
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .session(session)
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

        // Récupérer l'identifiant après connexion
        MockHttpSession authenticatedSession = (MockHttpSession) loginResult.getRequest().getSession(false);

        assertNotNull(authenticatedSession);

        String newSessionId = authenticatedSession.getId();

        // L'identifiant doit avoir changé
        assertNotEquals(oldSessionId, newSessionId);
    }

    @Test
    void shouldInvalidateCsrfTokenAfterAuthentication() {

        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse initialResponse = new MockHttpServletResponse();

        // 1. Générer un premier jeton CSRF
        CsrfToken token = repository.generateToken(request);
        repository.saveToken(token, request, initialResponse);

        Cookie initialCookie = initialResponse.getCookie("XSRF-TOKEN");
        assertNotNull(initialCookie);

        // 2. Simuler le navigateur qui possède ce cookie
        request.setCookies(initialCookie);

        MockHttpServletResponse loginResponse = new MockHttpServletResponse();

        var authentication = new UsernamePasswordAuthenticationToken(
                "coachtest@example.com",
                null,
                java.util.Collections.emptyList());

        // 3. Déclencher l'invalidation après authentification
        new CsrfAuthenticationStrategy(repository)
                .onAuthentication(authentication, request, loginResponse);

        // 4. Vérifier que le cookie est supprimé
        Cookie deletedCookie = loginResponse.getCookie("XSRF-TOKEN");

        assertNotNull(deletedCookie);
        org.junit.jupiter.api.Assertions.assertEquals(
                0, deletedCookie.getMaxAge());
    }

}
