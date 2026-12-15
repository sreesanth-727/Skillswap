package com.skillswap.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillswap.config.SecurityConfig;
import com.skillswap.dto.AuthDto.UserSummaryDto;
import com.skillswap.dto.DashboardDto.ActivityDto;
import com.skillswap.dto.DashboardDto.DashboardResponse;
import com.skillswap.dto.DashboardDto.DashboardStatsDto;
import com.skillswap.dto.ProfileDto.ProfileResponse;
import com.skillswap.dto.ProfileDto.ProfileStatsDto;
import com.skillswap.dto.ProfileDto.UpdateProfileRequest;
import com.skillswap.dto.SkillDto.AddUserSkillRequest;
import com.skillswap.dto.SkillDto.MySkillsResponse;
import com.skillswap.dto.SkillDto.SkillCatalogDto;
import com.skillswap.dto.SkillDto.UpdateUserSkillRequest;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import com.skillswap.exception.ApiException;
import com.skillswap.exception.GlobalExceptionHandler;
import com.skillswap.security.JwtService;
import com.skillswap.security.RestAccessDeniedHandler;
import com.skillswap.security.RestAuthenticationEntryPoint;
import com.skillswap.security.UserPrincipal;
import com.skillswap.service.DashboardService;
import com.skillswap.service.ProfileService;
import com.skillswap.service.SkillService;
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

@WebMvcTest({ProfileController.class, SkillController.class, DashboardController.class})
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
class ProfileSkillDashboardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ProfileService profileService;

    @MockitoBean
    private SkillService skillService;

    @MockitoBean
    private DashboardService dashboardService;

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
        mockMvc.perform(get("/api/profile/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/skills")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/skills/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
    }

    @Test
    void getAndUpdateProfileSucceedWithoutExposingPasswordHash() throws Exception {
        UserSkillDto teach = new UserSkillDto(10L, 1L, "Python", "programming", SkillType.TEACH, Proficiency.ADVANCED, Instant.now());
        ProfileResponse response = new ProfileResponse(
            1L, "Arun Kumar", "arun@example.com", "Backend developer", "👨‍💻", Instant.now(),
            List.of(teach), List.of(), new ProfileStatsDto(1, 0, 2)
        );
        when(profileService.getMyProfile(any(UserPrincipal.class))).thenReturn(response);
        when(profileService.updateMyProfile(any(UserPrincipal.class), any(UpdateProfileRequest.class)))
            .thenReturn(response);

        mockMvc.perform(get("/api/profile/me").header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("arun@example.com"))
            .andExpect(jsonPath("$.stats.teachSkillCount").value(1))
            .andExpect(content().string(not(containsString("hiddenHash"))))
            .andExpect(content().string(not(containsString("passwordHash"))));

        mockMvc.perform(put("/api/profile/me")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"fullName": "Arun Kumar", "bio": "Backend developer", "avatarEmoji": "👨‍💻"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.fullName").value("Arun Kumar"));
    }

    @Test
    void updateProfileRejectsInvalidBody() throws Exception {
        mockMvc.perform(put("/api/profile/me")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"fullName": ""}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.validationErrors.fullName").exists());
    }

    @Test
    void skillCatalogAndUserSkillCrudWorkAndEnforceAuthorization() throws Exception {
        when(skillService.listCatalog("py", "programming"))
            .thenReturn(List.of(new SkillCatalogDto(2L, "Python", "programming")));

        mockMvc.perform(get("/api/skills?q=py&category=programming")
                .header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Python"));

        UserSkillDto created = new UserSkillDto(
            15L, 2L, "Python", "programming", SkillType.TEACH, Proficiency.ADVANCED, Instant.now()
        );
        when(skillService.getMySkills(1L)).thenReturn(new MySkillsResponse(List.of(created), List.of()));
        when(skillService.addUserSkill(eq(1L), any(AddUserSkillRequest.class))).thenReturn(created);
        when(skillService.updateUserSkill(eq(1L), eq(15L), any(UpdateUserSkillRequest.class))).thenReturn(created);

        mockMvc.perform(get("/api/skills/me").header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.teachSkills[0].name").value("Python"));

        mockMvc.perform(post("/api/skills/me")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"skillName": "Python", "category": "programming", "skillType": "TEACH", "proficiency": "ADVANCED"}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(15));

        mockMvc.perform(put("/api/skills/me/15")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"proficiency": "ADVANCED"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.proficiency").value("ADVANCED"));

        doThrow(ApiException.forbidden("You are not allowed to modify this skill"))
            .when(skillService).deleteUserSkill(1L, 999L);

        mockMvc.perform(delete("/api/skills/me/999").header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.message").value("You are not allowed to modify this skill"));

        mockMvc.perform(delete("/api/skills/me/15").header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isNoContent());
        verify(skillService).deleteUserSkill(1L, 15L);
    }

    @Test
    void addUserSkillRejectsMissingFields() throws Exception {
        mockMvc.perform(post("/api/skills/me")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"skillName": ""}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.validationErrors.skillName").exists())
            .andExpect(jsonPath("$.validationErrors.skillType").exists());
    }

    @Test
    void dashboardReturnsAggregatedSummaryWithoutPasswordHash() throws Exception {
        DashboardResponse dashboard = new DashboardResponse(
            new UserSummaryDto(1L, "Arun Kumar", "arun@example.com", "Bio", "👨‍💻", Instant.now()),
            new DashboardStatsDto(1, 2, 3, 1),
            List.of(),
            List.of(),
            List.of(new ActivityDto(10L, "✨", "Welcome to SkillSwap!", "Ready!", Instant.now()))
        );
        when(dashboardService.getDashboard(any(UserPrincipal.class))).thenReturn(dashboard);

        mockMvc.perform(get("/api/dashboard").header(HttpHeaders.AUTHORIZATION, bearerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.stats.teachSkillCount").value(1))
            .andExpect(jsonPath("$.stats.learnGoalCount").value(2))
            .andExpect(jsonPath("$.stats.connectionCount").value(3))
            .andExpect(jsonPath("$.stats.pendingRequestCount").value(1))
            .andExpect(jsonPath("$.recentActivities[0].title").value("Welcome to SkillSwap!"))
            .andExpect(content().string(not(containsString("hiddenHash"))))
            .andExpect(content().string(not(containsString("passwordHash"))));
    }
}
