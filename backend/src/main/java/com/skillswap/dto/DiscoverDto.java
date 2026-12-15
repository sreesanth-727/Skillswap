package com.skillswap.dto;

import com.skillswap.dto.SkillDto.UserSkillDto;
import java.util.List;

/**
 * Response DTOs for paginated skill discovery results.
 * Never exposes email, passwordHash, or internal account fields.
 */
public final class DiscoverDto {

    private DiscoverDto() {
    }

    public record DiscoverUserDto(
        Long userId,
        String fullName,
        String avatarEmoji,
        String bio,
        List<UserSkillDto> teachSkills,
        List<UserSkillDto> learnSkills,
        String connectionStatus,
        Long connectionId
    ) {
    }

    public record PagedDiscoverResponse(
        List<DiscoverUserDto> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
    ) {
    }
}
