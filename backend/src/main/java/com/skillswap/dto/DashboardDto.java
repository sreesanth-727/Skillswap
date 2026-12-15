package com.skillswap.dto;

import com.skillswap.dto.AuthDto.UserSummaryDto;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Activity;
import java.time.Instant;
import java.util.List;

/**
 * Response DTOs for the authenticated dashboard overview endpoint.
 */
public final class DashboardDto {

    private DashboardDto() {
    }

    public record ActivityDto(
        Long id,
        String icon,
        String title,
        String description,
        Instant createdAt
    ) {
        public static ActivityDto from(Activity activity) {
            return new ActivityDto(
                activity.getId(),
                activity.getIcon(),
                activity.getTitle(),
                activity.getDescription(),
                activity.getCreatedAt()
            );
        }
    }

    public record DashboardStatsDto(
        int teachSkillCount,
        int learnGoalCount,
        long connectionCount,
        long pendingRequestCount
    ) {
    }

    public record DashboardResponse(
        UserSummaryDto user,
        DashboardStatsDto stats,
        List<UserSkillDto> teachSkills,
        List<UserSkillDto> learnSkills,
        List<ActivityDto> recentActivities
    ) {
    }
}
