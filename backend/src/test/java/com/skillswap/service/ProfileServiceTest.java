package com.skillswap.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillswap.dto.ProfileDto.ProfileResponse;
import com.skillswap.dto.ProfileDto.UpdateProfileRequest;
import com.skillswap.dto.SkillDto.MySkillsResponse;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Activity;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.User;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.ActivityRepository;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.security.UserPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class ProfileServiceTest {

    private UserRepository userRepository;
    private SkillService skillService;
    private ConnectionRepository connectionRepository;
    private ActivityRepository activityRepository;
    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        skillService = mock(SkillService.class);
        connectionRepository = mock(ConnectionRepository.class);
        activityRepository = mock(ActivityRepository.class);

        profileService = new ProfileService(
            userRepository,
            skillService,
            connectionRepository,
            activityRepository
        );
    }

    @Test
    void getMyProfileReturnsSkillsAndStats() {
        User user = new User("Priya", "priya@example.com", "secret-hash");
        ReflectionTestUtils.setField(user, "id", 3L);
        user.setBio("UI/UX enthusiast");

        when(userRepository.findById(3L)).thenReturn(Optional.of(user));
        when(skillService.getMySkills(3L)).thenReturn(new MySkillsResponse(
            List.of(new UserSkillDto(10L, 1L, "UI/UX Design", "design", SkillType.TEACH, Proficiency.ADVANCED, Instant.now())),
            List.of(new UserSkillDto(11L, 2L, "HTML", "programming", SkillType.LEARN, Proficiency.BEGINNER, Instant.now()))
        ));
        when(connectionRepository.countForUserByStatus(3L, ConnectionStatus.ACCEPTED)).thenReturn(4L);

        UserPrincipal principal = new UserPrincipal(3L, "priya@example.com", "Priya", "secret-hash");
        ProfileResponse profile = profileService.getMyProfile(principal);

        assertEquals("Priya", profile.fullName());
        assertEquals("UI/UX enthusiast", profile.bio());
        assertEquals(1, profile.stats().teachSkillCount());
        assertEquals(1, profile.stats().learnGoalCount());
        assertEquals(4L, profile.stats().connectionCount());
    }

    @Test
    void updateMyProfileUpdatesFieldsAndLogsActivity() {
        User user = new User("Priya", "priya@example.com", "secret-hash");
        ReflectionTestUtils.setField(user, "id", 3L);

        when(userRepository.findById(3L)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(skillService.getMySkills(3L)).thenReturn(new MySkillsResponse(List.of(), List.of()));
        when(connectionRepository.countForUserByStatus(3L, ConnectionStatus.ACCEPTED)).thenReturn(0L);

        UserPrincipal principal = new UserPrincipal(3L, "priya@example.com", "Priya", "secret-hash");
        ProfileResponse updated = profileService.updateMyProfile(
            principal,
            new UpdateProfileRequest("  Priya Nair ", " Product designer ", "👩‍🎨")
        );

        assertEquals("Priya Nair", updated.fullName());
        assertEquals("Product designer", updated.bio());
        assertEquals("👩‍🎨", updated.avatarEmoji());
        verify(activityRepository).save(any(Activity.class));
    }

    @Test
    void getMyProfileWithoutPrincipalThrowsUnauthorized() {
        ApiException ex = assertThrows(ApiException.class, () -> profileService.getMyProfile(null));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }
}
