
package com.malo.coach.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    private AuthService authService;
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        authService = new AuthService(userRepository, passwordEncoder);
    }

    // ========================================
    // TESTS D'INSCRIPTION
    // ========================================

    @Test
    void shouldRegisterUserWithHashedPassword() {
        RegisterRequest request = new RegisterRequest(
                "CoachTest",
                "coachtest@example.com",
                "TestCoach123!"
        );

        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        User user = authService.register(request);

        assertEquals("CoachTest", user.getUsername());
        assertEquals("coachtest@example.com", user.getEmail());
        assertNotEquals("TestCoach123!", user.getPasswordHash());
        assertTrue(passwordEncoder.matches(
                "TestCoach123!",
                user.getPasswordHash()
        ));

        verify(userRepository).save(any(User.class));
    }

    @Test
    void shouldRejectDuplicateEmail() {
        RegisterRequest request = new RegisterRequest(
                "CoachTest",
                "coachtest@example.com",
                "TestCoach123!"
        );

        when(userRepository.existsByEmail("coachtest@example.com"))
                .thenReturn(true);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> authService.register(request)
        );

        assertEquals(
                "Cette adresse email est déjà utilisée",
                exception.getMessage()
        );

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void shouldRejectDuplicateUsername() {
        RegisterRequest request = new RegisterRequest(
                "CoachTest",
                "coachtest@example.com",
                "TestCoach123!"
        );

        when(userRepository.existsByUsername("CoachTest"))
                .thenReturn(true);

        assertThrows(
                IllegalArgumentException.class,
                () -> authService.register(request)
        );

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void shouldNormalizeEmail() {
        RegisterRequest request = new RegisterRequest(
                "CoachTest",
                "  COACHTEST@EXAMPLE.COM  ",
                "TestCoach123!"
        );

        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        User user = authService.register(request);

        assertEquals("coachtest@example.com", user.getEmail());
    }

    // ========================================
    // TESTS DE CONNEXION
    // ========================================

    @Test
    void shouldLoginWithValidCredentials() {
        LoginRequest request = new LoginRequest(
                "coachtest@example.com",
                "TestCoach123!"
        );

        User user = new User(
                "CoachTest",
                "coachtest@example.com",
                passwordEncoder.encode("TestCoach123!")
        );

        when(userRepository.findByEmail("coachtest@example.com"))
                .thenReturn(Optional.of(user));

        User result = authService.login(request);

        assertEquals("CoachTest", result.getUsername());
        assertEquals("coachtest@example.com", result.getEmail());
    }

    @Test
    void shouldRejectWrongPassword() {
        LoginRequest request = new LoginRequest(
                "coachtest@example.com",
                "MauvaisMotDePasse"
        );

        User user = new User(
                "CoachTest",
                "coachtest@example.com",
                passwordEncoder.encode("TestCoach123!")
        );

        when(userRepository.findByEmail("coachtest@example.com"))
                .thenReturn(Optional.of(user));

        assertThrows(
                InvalidCredentialsException.class,
                () -> authService.login(request)
        );
    }

    @Test
    void shouldRejectUnknownEmail() {
        LoginRequest request = new LoginRequest(
                "inconnu@example.com",
                "TestCoach123!"
        );

        when(userRepository.findByEmail("inconnu@example.com"))
                .thenReturn(Optional.empty());

        assertThrows(
                InvalidCredentialsException.class,
                () -> authService.login(request)
        );
    }

    @Test
    void shouldNormalizeLoginEmail() {
        LoginRequest request = new LoginRequest(
                "  COACHTEST@EXAMPLE.COM  ",
                "TestCoach123!"
        );

        User user = new User(
                "CoachTest",
                "coachtest@example.com",
                passwordEncoder.encode("TestCoach123!")
        );

        when(userRepository.findByEmail("coachtest@example.com"))
                .thenReturn(Optional.of(user));

        User result = authService.login(request);

        assertEquals("coachtest@example.com", result.getEmail());

        verify(userRepository)
                .findByEmail("coachtest@example.com");
    }
}
