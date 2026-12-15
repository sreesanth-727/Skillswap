package com.skillswap.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.skillswap.dto.DashboardDto.DashboardResponse;
import com.skillswap.dto.SkillDto.MySkillsResponse;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Activity;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.User;
import com.skillswap.repository.ActivityRepository;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.security.UserPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class DashboardServiceTest {

    @Test
    void getDashboardAggregatesStatsSkillsAndActivities() {
        UserRepository userRepository = mock(UserRepository.class);
        SkillService skillService = mock(SkillService.class);
        ConnectionRepository connectionRepository = mock(ConnectionRepository.class);
        ActivityRepository activityRepository = mock(ActivityRepository.class);

        DashboardService dashboardService = new DashboardService(
            userRepository,
            skillService,
            connectionRepository,
            activityRepository
        );

        User user = new User("Rahul", "rahul@example.com", "secret-hash");
        ReflectionTestUtils.setField(user, "id", 8L);

        when(userRepository.findById(8L)).thenReturn(Optional.of(user));
        when(skillService.getMySkills(8L)).thenReturn(new MySkillsResponse(
            List.of(new UserSkillDto(1L, 10L, "Java", "programming", SkillType.TEACH, Proficiency.INTERMEDIATE, Instant.now())),
            List.of(new UserSkillDto(2L, 11L, "Python", "programming", SkillType.LEARN, Proficiency.BEGINNER, Instant.now()))
        ));
        when(connectionRepository.countForUserByStatus(8L, ConnectionStatus.ACCEPTED)).thenReturn(5L);
        when(connectionRepository.countForUserByStatus(8L, ConnectionStatus.PENDING)).thenReturn(2L);

        Activity activity = new Activity(user, "✨", "Welcome!", "Ready to learn.");
        ReflectionTestUtils.setField(activity, "id", 100L);
        when(activityRepository.findTop20ByUserIdOrderByCreatedAtDesc(8L)).thenReturn(List.of(activity));

        UserPrincipal principal = new UserPrincipal(8L, "rahul@example.com", "Rahul", "secret-hash");
        DashboardResponse response = dashboardService.getDashboard(principal);

        assertEquals("Rahul", response.user().fullName());
        assertEquals(1, response.stats().teachSkillCount());
        assertEquals(1, response.stats().learnGoalCount());
        assertEquals(5L, response.stats().connectionCount());
        assertEquals(2L, response.stats().pendingRequestCount());
        assertEquals(1, response.recentActivities().size());
        assertEquals("Welcome!", response.recentActivities().get(0).title());
    }
}
