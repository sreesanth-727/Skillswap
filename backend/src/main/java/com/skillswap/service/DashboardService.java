package com.skillswap.service;

import com.skillswap.dto.AuthDto.UserSummaryDto;
import com.skillswap.dto.DashboardDto.ActivityDto;
import com.skillswap.dto.DashboardDto.DashboardResponse;
import com.skillswap.dto.DashboardDto.DashboardStatsDto;
import com.skillswap.dto.SkillDto.MySkillsResponse;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.User;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.ActivityRepository;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.security.UserPrincipal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aggregates user summary, skill counts, connection counts, and recent activities for the dashboard.
 */
@Service
public class DashboardService {

    private final UserRepository userRepository;
    private final SkillService skillService;
    private final ConnectionRepository connectionRepository;
    private final ActivityRepository activityRepository;

    public DashboardService(
        UserRepository userRepository,
        SkillService skillService,
        ConnectionRepository connectionRepository,
        ActivityRepository activityRepository
    ) {
        this.userRepository = userRepository;
        this.skillService = skillService;
        this.connectionRepository = connectionRepository;
        this.activityRepository = activityRepository;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            throw ApiException.unauthorized("Authentication required");
        }

        User user = userRepository.findById(principal.getId())
            .orElseThrow(() -> ApiException.unauthorized("Authentication required"));

        MySkillsResponse skills = skillService.getMySkills(user.getId());
        long acceptedConnections = connectionRepository.countForUserByStatus(
            user.getId(),
            ConnectionStatus.ACCEPTED
        );
        long pendingRequests = connectionRepository.countForUserByStatus(
            user.getId(),
            ConnectionStatus.PENDING
        );

        List<ActivityDto> recentActivities = activityRepository
            .findTop20ByUserIdOrderByCreatedAtDesc(user.getId())
            .stream()
            .map(ActivityDto::from)
            .toList();

        DashboardStatsDto stats = new DashboardStatsDto(
            skills.teachSkills().size(),
            skills.learnSkills().size(),
            acceptedConnections,
            pendingRequests
        );

        return new DashboardResponse(
            UserSummaryDto.from(user),
            stats,
            skills.teachSkills(),
            skills.learnSkills(),
            recentActivities
        );
    }
}
