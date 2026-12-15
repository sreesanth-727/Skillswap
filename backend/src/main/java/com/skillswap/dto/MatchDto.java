package com.skillswap.dto;

import com.skillswap.ai.MatchType;
import com.skillswap.dto.SkillDto.UserSkillDto;
import java.util.List;

/**
 * Response DTOs for AI-powered skill match recommendations.
 * Never exposes email, passwordHash, or internal account fields.
 */
public final class MatchDto {

    private MatchDto() {
    }

    public record MatchUserDto(
        Long userId,
        String fullName,
        String avatarEmoji,
        String bio,
        int matchScore,
        MatchType matchType,
        String explanation,
        String provider,
        List<String> matchedSkillsYouLearn,
        List<String> matchedSkillsYouTeach,
        List<UserSkillDto> teachSkills,
        List<UserSkillDto> learnSkills,
        String connectionStatus
    ) {
    }

    public record PagedMatchResponse(
        List<MatchUserDto> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        String provider,
        int currentUserTeachCount,
        int currentUserLearnCount
    ) {
    }
}
