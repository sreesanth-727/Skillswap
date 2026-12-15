package com.skillswap.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillswap.dto.AuthDto.AuthResponse;
import com.skillswap.dto.AuthDto.LoginRequest;
import com.skillswap.dto.AuthDto.RegisterRequest;
import com.skillswap.dto.AuthDto.UserSummaryDto;
import com.skillswap.entity.Activity;
import com.skillswap.entity.User;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.ActivityRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.security.JwtProperties;
import com.skillswap.security.JwtService;
import com.skillswap.security.UserPrincipal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class AuthServiceTest {

    private static final String TEST_SECRET = "test-only-jwt-signing-secret-at-least-32-bytes";

    private UserRepository userRepository;
    private ActivityRepository activityRepository;
    private PasswordEncoder passwordEncoder;
    private AuthenticationManager authenticationManager;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        activityRepository = mock(ActivityRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        authenticationManager = mock(AuthenticationManager.class);

        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        properties.setExpirationMs(3_600_000L);
        jwtService = new JwtService(properties);

        authService = new AuthService(
            userRepository,
            activityRepository,
            passwordEncoder,
            authenticationManager,
            jwtService
        );
    }

    @Test
    void registerHashesPasswordSavesActivityAndReturnsJwt() {
        when(userRepository.existsByEmailIgnoreCase("priya@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 15L);
            return user;
        });

        AuthResponse response = authService.register(
            new RegisterRequest("  Priya Nair ", "PRIYA@Example.com ", "secret123")
        );

        assertNotNull(response.token());
        assertEquals("Bearer", response.tokenType());
        assertEquals(15L, response.user().id());
        assertEquals("Priya Nair", response.user().fullName());
        assertEquals("priya@example.com", response.user().email());

        verify(userRepository).save(any(User.class));
        verify(activityRepository).save(any(Activity.class));
        assertEquals("priya@example.com", jwtService.extractUsername(response.token()).orElseThrow());
    }

    @Test
    void registerRejectsDuplicateEmailWithConflict() {
        when(userRepository.existsByEmailIgnoreCase("arun@example.com")).thenReturn(true);

        ApiException ex = assertThrows(
            ApiException.class,
            () -> authService.register(new RegisterRequest("Arun", "Arun@example.com", "password123"))
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void loginAuthenticatesAndReturnsJwt() {
        User user = new User("Rahul", "rahul@example.com", passwordEncoder.encode("pass1234"));
        ReflectionTestUtils.setField(user, "id", 21L);
        UserPrincipal principal = new UserPrincipal(21L, "rahul@example.com", "Rahul", user.getPasswordHash());

        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);
        when(userRepository.findById(21L)).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest("RAHUL@example.com", "pass1234"));

        assertNotNull(response.token());
        assertNotEquals("pass1234", user.getPasswordHash());
        assertTrue(passwordEncoder.matches("pass1234", user.getPasswordHash()));
        assertEquals("rahul@example.com", response.user().email());
    }

    @Test
    void loginRejectsInvalidCredentials() {
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
            .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThrows(
            BadCredentialsException.class,
            () -> authService.login(new LoginRequest("rahul@example.com", "wrongpass"))
        );
    }

    @Test
    void getCurrentUserReturnsUserSummary() {
        User user = new User("Sneha", "sneha@example.com", "hashed");
        ReflectionTestUtils.setField(user, "id", 30L);
        when(userRepository.findById(30L)).thenReturn(Optional.of(user));

        UserPrincipal principal = new UserPrincipal(30L, "sneha@example.com", "Sneha", "hashed");
        UserSummaryDto summary = authService.getCurrentUser(principal);

        assertEquals(30L, summary.id());
        assertEquals("Sneha", summary.fullName());
        assertEquals("sneha@example.com", summary.email());
    }

    @Test
    void getCurrentUserWithoutPrincipalThrowsUnauthorized() {
        ApiException ex = assertThrows(ApiException.class, () -> authService.getCurrentUser(null));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }
}
