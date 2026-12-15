package com.skillswap.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillswap.ai.MatchType;
import com.skillswap.config.SecurityConfig;
import com.skillswap.dto.MatchDto.MatchUserDto;
import com.skillswap.dto.MatchDto.PagedMatchResponse;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import com.skillswap.exception.GlobalExceptionHandler;
import com.skillswap.security.JwtService;
import com.skillswap.security.RestAccessDeniedHandler;
import com.skillswap.security.RestAuthenticationEntryPoint;
import com.skillswap.security.UserPrincipal;
import com.skillswap.service.MatchService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MatchController.class)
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
class MatchControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private MatchService matchService;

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
        mockMvc.perform(get("/api/matches")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/matches/refresh")).andExpect(status().isUnauthorized());
    }

    @Test
    void getMatchesReturnsFilteredPagedMatchesWithoutSensitiveData() throws Exception {
        MatchUserDto match = new MatchUserDto(
            2L,
            "Rahul",
            "👨‍💻",
            "Java developer",
            91,
            MatchType.TWO_WAY,
            "Two-way match: Rahul can teach you Java and wants to learn Python from you.",
            "local",
            List.of("Java"),
            List.of("Python"),
            List.of(new UserSkillDto(10L, 1L, "Java", "programming", SkillType.TEACH, Proficiency.ADVANCED, Instant.now())),
            List.of(new UserSkillDto(11L, 2L, "Python", "programming", SkillType.LEARN, Proficiency.INTERMEDIATE, Instant.now())),
            "NONE"
        );
        PagedMatchResponse response = new PagedMatchResponse(
            List.of(match), 0, 5, 1, 1, false, "local", 1, 1
        );

        when(matchService.findMatches(1L, MatchType.TWO_WAY, "programming", 70, "rahul", 0, 5))
            .thenReturn(response);

        mockMvc.perform(get("/api/matches?matchType=TWO_WAY&category=programming&minScore=70&q=rahul&page=0&size=5")
                .header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].fullName").value("Rahul"))
            .andExpect(jsonPath("$.content[0].matchScore").value(91))
            .andExpect(jsonPath("$.content[0].matchType").value("TWO_WAY"))
            .andExpect(jsonPath("$.provider").value("local"))
            .andExpect(content().string(not(containsString("passwordHash"))))
            .andExpect(content().string(not(containsString("hiddenHash"))))
            .andExpect(content().string(not(containsString("@example.com"))));
    }

    @Test
    void refreshMatchesReturnsRecomputedPage() throws Exception {
        PagedMatchResponse refreshed = new PagedMatchResponse(
            List.of(), 0, 12, 0, 0, false, "local", 1, 1
        );
        when(matchService.refreshMatches(1L, null, null, 0, null, 0, 12)).thenReturn(refreshed);

        mockMvc.perform(post("/api/matches/refresh")
                .header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.provider").value("local"))
            .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void invalidMatchParametersReturn400() throws Exception {
        mockMvc.perform(get("/api/matches?minScore=101&page=-1&size=60")
                .header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/matches?matchType=INVALID")
                .header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }
}
