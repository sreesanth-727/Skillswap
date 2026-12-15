package com.skillswap.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillswap.config.SecurityConfig;
import com.skillswap.dto.ConnectionDto.ConnectionItemDto;
import com.skillswap.dto.ConnectionDto.ConnectionPeerDto;
import com.skillswap.dto.ConnectionDto.ConnectionsOverviewDto;
import com.skillswap.dto.ConnectionDto.CreateConnectionRequest;
import com.skillswap.dto.ConnectionDto.RespondConnectionRequest;
import com.skillswap.dto.DiscoverDto.DiscoverUserDto;
import com.skillswap.dto.DiscoverDto.PagedDiscoverResponse;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import com.skillswap.exception.ApiException;
import com.skillswap.exception.GlobalExceptionHandler;
import com.skillswap.security.JwtService;
import com.skillswap.security.RestAccessDeniedHandler;
import com.skillswap.security.RestAuthenticationEntryPoint;
import com.skillswap.security.UserPrincipal;
import com.skillswap.service.ConnectionService;
import com.skillswap.service.DiscoveryService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({DiscoveryController.class, ConnectionController.class})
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
class DiscoveryAndConnectionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private DiscoveryService discoveryService;

    @MockitoBean
    private ConnectionService connectionService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    private String bearerToken;

    @BeforeEach
    void setUp() {
        UserPrincipal principal = new UserPrincipal(1L, "arun@example.com", "Arun Kumar", "$2a$10$hiddenHash");
        when(userDetailsService.loadUserByUsername("arun@example.com")).thenReturn(principal);
        bearerToken = "Bearer " + jwtService.generateToken(principal);
    }

    @Test
    void unauthenticatedRequestsAreRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/discover")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/connections")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/connections/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/connections")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/connections/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void discoverReturnsFilteredPagedUsersWithoutSensitiveFields() throws Exception {
        DiscoverUserDto priya = new DiscoverUserDto(
            2L,
            "Priya",
            "👩‍🎨",
            "UI/UX Designer",
            List.of(new UserSkillDto(10L, 1L, "UI/UX Design", "design", SkillType.TEACH, Proficiency.ADVANCED, Instant.now())),
            List.of(new UserSkillDto(11L, 2L, "HTML", "programming", SkillType.LEARN, Proficiency.BEGINNER, Instant.now())),
            "NONE",
            null
        );
        PagedDiscoverResponse page = new PagedDiscoverResponse(List.of(priya), 0, 6, 1, 1, false);

        when(discoveryService.discoverUsers(
            1L, "ui", "design", SkillType.TEACH, Proficiency.ADVANCED, 0, 6
        )).thenReturn(page);

        mockMvc.perform(get("/api/discover?q=ui&category=design&skillType=TEACH&proficiency=ADVANCED&page=0&size=6")
                .header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].fullName").value("Priya"))
            .andExpect(jsonPath("$.content[0].connectionStatus").value("NONE"))
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(6))
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(content().string(not(containsString("passwordHash"))))
            .andExpect(content().string(not(containsString("hiddenHash"))))
            .andExpect(content().string(not(containsString("@example.com"))));
    }

    @Test
    void discoverValidatesQueryParamsAndPagination() throws Exception {
        mockMvc.perform(get("/api/discover?page=-1&size=100")
                .header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/discover?skillType=UNKNOWN")
                .header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void connectionCrudLifecycleAndAuthorizationWork() throws Exception {
        ConnectionPeerDto arun = new ConnectionPeerDto(1L, "Arun Kumar", "👨‍💻", null);
        ConnectionPeerDto priya = new ConnectionPeerDto(2L, "Priya", "👩‍🎨", "Designer");
        ConnectionItemDto created = new ConnectionItemDto(
            10L, ConnectionStatus.PENDING, "OUTGOING", "Let's swap!", arun, priya, Instant.now(), Instant.now()
        );
        ConnectionItemDto accepted = new ConnectionItemDto(
            10L, ConnectionStatus.ACCEPTED, "INCOMING", "Let's swap!", arun, priya, Instant.now(), Instant.now()
        );

        when(connectionService.createConnection(eq(1L), any(CreateConnectionRequest.class)))
            .thenReturn(created);
        when(connectionService.listConnections(1L))
            .thenReturn(new ConnectionsOverviewDto(List.of(), List.of(created), List.of()));
        when(connectionService.getConnection(1L, 10L)).thenReturn(created);
        when(connectionService.respondToConnection(eq(1L), eq(10L), any(RespondConnectionRequest.class)))
            .thenReturn(accepted);

        mockMvc.perform(post("/api/connections")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"recipientId": 2, "message": "Let's swap!"}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(10))
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(content().string(not(containsString("passwordHash"))))
            .andExpect(content().string(not(containsString("@example.com"))));

        mockMvc.perform(get("/api/connections").header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.outgoing[0].id").value(10));

        mockMvc.perform(get("/api/connections/10").header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(10));

        mockMvc.perform(patch("/api/connections/10")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"status": "ACCEPTED"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    void connectionValidationConflictsAndForbiddenErrorsReturnExpectedStatuses() throws Exception {
        mockMvc.perform(post("/api/connections")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.validationErrors.recipientId").exists());

        when(connectionService.createConnection(eq(1L), any(CreateConnectionRequest.class)))
            .thenThrow(ApiException.conflict("A connection request is already pending with this user"));

        mockMvc.perform(post("/api/connections")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"recipientId": 2}
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409));

        when(connectionService.getConnection(1L, 99L))
            .thenThrow(ApiException.forbidden("You are not allowed to access this connection"));

        mockMvc.perform(get("/api/connections/99").header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.status").value(403));
    }
}
