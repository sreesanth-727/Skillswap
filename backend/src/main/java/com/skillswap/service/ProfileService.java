package com.skillswap.service;

import com.skillswap.dto.ProfileDto.ProfileResponse;
import com.skillswap.dto.ProfileDto.UpdateProfileRequest;
import com.skillswap.dto.SkillDto.MySkillsResponse;
import com.skillswap.entity.Activity;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.User;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.ActivityRepository;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages retrieving and updating the authenticated user's profile.
 */
@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final SkillService skillService;
    private final ConnectionRepository connectionRepository;
    private final ActivityRepository activityRepository;

    public ProfileService(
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
    public ProfileResponse getMyProfile(UserPrincipal principal) {
        User user = requireAuthenticatedUser(principal);
        return buildProfileResponse(user);
    }

    @Transactional
    public ProfileResponse updateMyProfile(UserPrincipal principal, UpdateProfileRequest request) {
        User user = requireAuthenticatedUser(principal);

        user.setFullName(request.fullName().trim());
        user.setBio(normalizeBio(request.bio()));
        if (request.avatarEmoji() != null && !request.avatarEmoji().isBlank()) {
            user.setAvatarEmoji(request.avatarEmoji().trim());
        }

        User saved = userRepository.save(user);
        activityRepository.save(new Activity(
            saved,
            "👤",
            "Updated profile",
            "Your profile details were updated."
        ));

        return buildProfileResponse(saved);
    }

    private ProfileResponse buildProfileResponse(User user) {
        MySkillsResponse skills = skillService.getMySkills(user.getId());
        long connectionCount = connectionRepository.countForUserByStatus(
            user.getId(),
            ConnectionStatus.ACCEPTED
        );
        return ProfileResponse.from(
            user,
            skills.teachSkills(),
            skills.learnSkills(),
            connectionCount
        );
    }

    private User requireAuthenticatedUser(UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            throw ApiException.unauthorized("Authentication required");
        }
        return userRepository.findById(principal.getId())
            .orElseThrow(() -> ApiException.unauthorized("Authentication required"));
    }

    private String normalizeBio(String bio) {
        if (bio == null || bio.isBlank()) {
            return null;
        }
        return bio.trim();
    }
}
