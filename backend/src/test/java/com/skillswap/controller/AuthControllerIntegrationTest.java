package com.skillswap.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillswap.config.SecurityConfig;
import com.skillswap.dto.AuthDto.AuthResponse;
import com.skillswap.dto.AuthDto.LoginRequest;
import com.skillswap.dto.AuthDto.RegisterRequest;
import com.skillswap.dto.AuthDto.UserSummaryDto;
import com.skillswap.exception.ApiException;
import com.skillswap.exception.GlobalExceptionHandler;
import com.skillswap.security.JwtService;
import com.skillswap.security.RestAccessDeniedHandler;
import com.skillswap.security.RestAuthenticationEntryPoint;
import com.skillswap.security.UserPrincipal;
import com.skillswap.service.AuthService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import({
    SecurityConfig.class,
    JwtService.class,
    RestAuthenticationEntryPoint.class,
    RestAccessDeniedHandler.class,
    GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
    "skillswap.jwt.secret=test-only-jwt-signing-secret-at-least-32-bytes",
    "skillswap.jwt.expiration-ms=3600000"
})
class AuthControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    void registerReturnsCreatedAuthResponseWithoutPasswordHash() throws Exception {
        UserSummaryDto summary = new UserSummaryDto(
            1L, "Arun Kumar", "arun@example.com", null, "👨‍💻", Instant.now()
        );
        when(authService.register(any(RegisterRequest.class)))
            .thenReturn(new AuthResponse("jwt-token-value", "Bearer", 3600000L, summary));

        String payload = """
            {
              "fullName": "Arun Kumar",
              "email": "arun@example.com",
              "password": "password123"
            }
            """;

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.token").value("jwt-token-value"))
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.user.email").value("arun@example.com"))
            .andExpect(content().string(not(containsString("passwordHash"))));
    }

    @Test
    void registerValidatesRequestFields() throws Exception {
        String invalidPayload = """
            {
              "fullName": "",
              "email": "not-an-email",
              "password": "123"
            }
            """;

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalidPayload))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.validationErrors.fullName").exists())
            .andExpect(jsonPath("$.validationErrors.email").exists())
            .andExpect(jsonPath("$.validationErrors.password").exists());
    }

    @Test
    void registerDuplicateEmailReturnsConflict() throws Exception {
        when(authService.register(any(RegisterRequest.class)))
            .thenThrow(ApiException.conflict("Email is already registered"));

        String payload = """
            {
              "fullName": "Arun Kumar",
              "email": "arun@example.com",
              "password": "password123"
            }
            """;

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409))
            .andExpect(jsonPath("$.message").value("Email is already registered"));
    }

    @Test
    void loginValidCredentialsReturnsToken() throws Exception {
        UserSummaryDto summary = new UserSummaryDto(
            2L, "Priya", "priya@example.com", null, "👨‍💻", Instant.now()
        );
        when(authService.login(any(LoginRequest.class)))
            .thenReturn(new AuthResponse("login-jwt", "Bearer", 3600000L, summary));

        String payload = """
            {
              "email": "priya@example.com",
              "password": "password123"
            }
            """;

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").value("login-jwt"))
            .andExpect(jsonPath("$.user.email").value("priya@example.com"));
    }

    @Test
    void loginInvalidCredentialsReturnsUnauthorized() throws Exception {
        when(authService.login(any(LoginRequest.class)))
            .thenThrow(new BadCredentialsException("Bad credentials"));

        String payload = """
            {
              "email": "priya@example.com",
              "password": "wrongpassword"
            }
            """;

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void meWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void meWithValidJwtReturnsAuthenticatedUserSummary() throws Exception {
        UserPrincipal principal = new UserPrincipal(5L, "rahul@example.com", "Rahul", "$2a$10$secretHash");
        when(userDetailsService.loadUserByUsername("rahul@example.com")).thenReturn(principal);

        UserSummaryDto summary = new UserSummaryDto(
            5L, "Rahul", "rahul@example.com", "Learning Python", "👨‍💻", Instant.now()
        );
        when(authService.getCurrentUser(any(UserPrincipal.class))).thenReturn(summary);

        String validJwt = jwtService.generateToken(principal);

        mockMvc.perform(get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validJwt))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(5))
            .andExpect(jsonPath("$.fullName").value("Rahul"))
            .andExpect(jsonPath("$.email").value("rahul@example.com"))
            .andExpect(content().string(not(containsString("secretHash"))))
            .andExpect(content().string(not(containsString("passwordHash"))));
    }
}
