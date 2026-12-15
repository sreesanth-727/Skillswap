package com.skillswap.dto;

import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Request and response DTOs for the authenticated user's profile endpoints.
 */
public final class ProfileDto {

    private ProfileDto() {
    }

    public record ProfileStatsDto(
        int teachSkillCount,
        int learnGoalCount,
        long connectionCount
    ) {
    }

    public record ProfileResponse(
        Long id,
        String fullName,
        String email,
        String bio,
        String avatarEmoji,
        Instant createdAt,
        List<UserSkillDto> teachSkills,
        List<UserSkillDto> learnSkills,
        ProfileStatsDto stats
    ) {
        public static ProfileResponse from(
            User user,
            List<UserSkillDto> teachSkills,
            List<UserSkillDto> learnSkills,
            long connectionCount
        ) {
            return new ProfileResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getBio(),
                user.getAvatarEmoji(),
                user.getCreatedAt(),
                teachSkills,
                learnSkills,
                new ProfileStatsDto(teachSkills.size(), learnSkills.size(), connectionCount)
            );
        }
    }

    public record UpdateProfileRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
        String fullName,

        @Size(max = 2000, message = "Bio must not exceed 2000 characters")
        String bio,

        @Size(max = 16, message = "Avatar emoji must not exceed 16 characters")
        String avatarEmoji
    ) {
    }
}
