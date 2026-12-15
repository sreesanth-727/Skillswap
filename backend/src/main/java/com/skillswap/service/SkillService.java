package com.skillswap.service;

import com.skillswap.dto.SkillDto.AddUserSkillRequest;
import com.skillswap.dto.SkillDto.MySkillsResponse;
import com.skillswap.dto.SkillDto.SkillCatalogDto;
import com.skillswap.dto.SkillDto.UpdateUserSkillRequest;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Activity;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.Skill;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.User;
import com.skillswap.entity.UserSkill;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.ActivityRepository;
import com.skillswap.repository.AiMatchCacheRepository;
import com.skillswap.repository.SkillRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.repository.UserSkillRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages the skill catalog and authenticated user's teach/learn skills.
 */
@Service
public class SkillService {

    private final SkillRepository skillRepository;
    private final UserSkillRepository userSkillRepository;
    private final UserRepository userRepository;
    private final ActivityRepository activityRepository;
    private final AiMatchCacheRepository aiMatchCacheRepository;

    public SkillService(
        SkillRepository skillRepository,
        UserSkillRepository userSkillRepository,
        UserRepository userRepository,
        ActivityRepository activityRepository,
        AiMatchCacheRepository aiMatchCacheRepository
    ) {
        this.skillRepository = skillRepository;
        this.userSkillRepository = userSkillRepository;
        this.userRepository = userRepository;
        this.activityRepository = activityRepository;
        this.aiMatchCacheRepository = aiMatchCacheRepository;
    }

    @Transactional(readOnly = true)
    public List<SkillCatalogDto> listCatalog(String query, String category) {
        String normalizedQuery = normalizeBlankToNull(query);
        String normalizedCategory = normalizeCategoryFilter(category);

        return skillRepository.searchCatalog(normalizedQuery, normalizedCategory)
            .stream()
            .map(SkillCatalogDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public MySkillsResponse getMySkills(Long userId) {
        List<UserSkill> allSkills = userSkillRepository.findByUserIdOrderByCreatedAtDesc(userId);
        List<UserSkillDto> teachSkills = new ArrayList<>();
        List<UserSkillDto> learnSkills = new ArrayList<>();

        for (UserSkill userSkill : allSkills) {
            UserSkillDto dto = UserSkillDto.from(userSkill);
            if (userSkill.getSkillType() == SkillType.TEACH) {
                teachSkills.add(dto);
            } else {
                learnSkills.add(dto);
            }
        }
        return new MySkillsResponse(teachSkills, learnSkills);
    }

    @Transactional
    public UserSkillDto addUserSkill(Long userId, AddUserSkillRequest request) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> ApiException.unauthorized("Authentication required"));

        String cleanSkillName = request.skillName().trim();
        String normalizedCategory = normalizeSkillCategory(request.category());

        Skill skill = skillRepository.findByNameIgnoreCase(cleanSkillName)
            .orElseGet(() -> skillRepository.save(new Skill(cleanSkillName, normalizedCategory)));

        if (userSkillRepository.existsByUserIdAndSkillIdAndSkillType(
            userId,
            skill.getId(),
            request.skillType()
        )) {
            throw ApiException.conflict(
                "Skill '" + skill.getName() + "' is already in your " + request.skillType() + " list"
            );
        }

        Proficiency proficiency = request.proficiency() != null
            ? request.proficiency()
            : Proficiency.INTERMEDIATE;

        UserSkill saved = userSkillRepository.save(
            new UserSkill(user, skill, request.skillType(), proficiency)
        );

        String icon = request.skillType() == SkillType.TEACH ? "💡" : "🎯";
        String title = request.skillType() == SkillType.TEACH
            ? "Added teaching skill: " + skill.getName()
            : "Added learning goal: " + skill.getName();
        activityRepository.save(new Activity(
            user,
            icon,
            title,
            "Proficiency set to " + proficiency.name().toLowerCase(Locale.ROOT) + "."
        ));
        aiMatchCacheRepository.deleteByUserIdOrMatchedUserId(userId);

        return UserSkillDto.from(saved);
    }

    @Transactional
    public UserSkillDto updateUserSkill(Long userId, Long userSkillId, UpdateUserSkillRequest request) {
        UserSkill userSkill = findOwnedUserSkill(userId, userSkillId);

        if (request.skillType() != null && request.skillType() != userSkill.getSkillType()) {
            if (userSkillRepository.existsByUserIdAndSkillIdAndSkillType(
                userId,
                userSkill.getSkill().getId(),
                request.skillType()
            )) {
                throw ApiException.conflict(
                    "Skill '" + userSkill.getSkill().getName() + "' already exists in your "
                        + request.skillType() + " list"
                );
            }
            userSkill.setSkillType(request.skillType());
        }

        userSkill.setProficiency(request.proficiency());
        UserSkill updated = userSkillRepository.save(userSkill);
        aiMatchCacheRepository.deleteByUserIdOrMatchedUserId(userId);
        return UserSkillDto.from(updated);
    }

    @Transactional
    public void deleteUserSkill(Long userId, Long userSkillId) {
        UserSkill userSkill = findOwnedUserSkill(userId, userSkillId);
        String skillName = userSkill.getSkill().getName();
        User owner = userSkill.getUser();

        userSkillRepository.delete(userSkill);

        activityRepository.save(new Activity(
            owner,
            "✏️",
            "Removed skill: " + skillName,
            "Updated your skill profile."
        ));
        aiMatchCacheRepository.deleteByUserIdOrMatchedUserId(userId);
    }

    private UserSkill findOwnedUserSkill(Long userId, Long userSkillId) {
        UserSkill userSkill = userSkillRepository.findWithUserAndSkillById(userSkillId)
            .orElseThrow(() -> ApiException.notFound("User skill not found"));

        if (!userSkill.getUser().getId().equals(userId)) {
            throw ApiException.forbidden("You are not allowed to modify this skill");
        }
        return userSkill;
    }

    private String normalizeBlankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String normalizeCategoryFilter(String category) {
        if (category == null || category.isBlank() || "all".equalsIgnoreCase(category.trim())) {
            return null;
        }
        return category.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeSkillCategory(String category) {
        if (category == null || category.isBlank()) {
            return "other";
        }
        return category.trim().toLowerCase(Locale.ROOT);
    }
}
