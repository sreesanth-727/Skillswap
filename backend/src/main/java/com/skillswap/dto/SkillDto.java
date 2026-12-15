package com.skillswap.dto;

import com.skillswap.entity.Proficiency;
import com.skillswap.entity.Skill;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.UserSkill;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Request and response DTOs for skill catalog and user skill management endpoints.
 */
public final class SkillDto {

    private SkillDto() {
    }

    public record SkillCatalogDto(
        Long id,
        String name,
        String category
    ) {
        public static SkillCatalogDto from(Skill skill) {
            return new SkillCatalogDto(skill.getId(), skill.getName(), skill.getCategory());
        }
    }

    public record UserSkillDto(
        Long id,
        Long skillId,
        String name,
        String category,
        SkillType skillType,
        Proficiency proficiency,
        Instant createdAt
    ) {
        public static UserSkillDto from(UserSkill userSkill) {
            Skill skill = userSkill.getSkill();
            return new UserSkillDto(
                userSkill.getId(),
                skill.getId(),
                skill.getName(),
                skill.getCategory(),
                userSkill.getSkillType(),
                userSkill.getProficiency(),
                userSkill.getCreatedAt()
            );
        }
    }

    public record MySkillsResponse(
        List<UserSkillDto> teachSkills,
        List<UserSkillDto> learnSkills
    ) {
    }

    public record AddUserSkillRequest(
        @NotBlank(message = "Skill name is required")
        @Size(min = 1, max = 100, message = "Skill name must be between 1 and 100 characters")
        String skillName,

        @Size(max = 50, message = "Category must not exceed 50 characters")
        String category,

        @NotNull(message = "Skill type is required")
        SkillType skillType,

        Proficiency proficiency
    ) {
    }

    public record UpdateUserSkillRequest(
        @NotNull(message = "Proficiency is required")
        Proficiency proficiency,

        SkillType skillType
    ) {
    }
}
