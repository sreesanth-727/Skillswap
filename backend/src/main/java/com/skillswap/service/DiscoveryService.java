package com.skillswap.service;

import com.skillswap.dto.DiscoverDto.DiscoverUserDto;
import com.skillswap.dto.DiscoverDto.PagedDiscoverResponse;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.Connection;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.User;
import com.skillswap.entity.UserSkill;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.repository.UserSkillRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provides paginated, N+1-free skill discovery across users.
 */
@Service
public class DiscoveryService {

    private static final int MAX_PAGE_SIZE = 50;

    private final UserRepository userRepository;
    private final UserSkillRepository userSkillRepository;
    private final ConnectionRepository connectionRepository;

    public DiscoveryService(
        UserRepository userRepository,
        UserSkillRepository userSkillRepository,
        ConnectionRepository connectionRepository
    ) {
        this.userRepository = userRepository;
        this.userSkillRepository = userSkillRepository;
        this.connectionRepository = connectionRepository;
    }

    @Transactional(readOnly = true)
    public PagedDiscoverResponse discoverUsers(
        Long currentUserId,
        String query,
        String category,
        SkillType skillType,
        Proficiency proficiency,
        int page,
        int size
    ) {
        if (page < 0) {
            throw ApiException.badRequest("Page index must be 0 or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw ApiException.badRequest("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }

        String normalizedQuery = normalizeBlankToNull(query);
        String normalizedCategory = normalizeCategoryFilter(category);

        Page<User> userPage = userRepository.discoverUsers(
            currentUserId,
            normalizedQuery,
            normalizedCategory,
            skillType,
            proficiency,
            PageRequest.of(page, size)
        );

        if (userPage.isEmpty()) {
            return new PagedDiscoverResponse(
                List.of(),
                userPage.getNumber(),
                userPage.getSize(),
                userPage.getTotalElements(),
                userPage.getTotalPages(),
                userPage.hasNext()
            );
        }

        List<Long> targetUserIds = userPage.getContent().stream().map(User::getId).toList();
        Map<Long, List<UserSkillDto>> teachByUser = new HashMap<>();
        Map<Long, List<UserSkillDto>> learnByUser = new HashMap<>();

        for (UserSkill us : userSkillRepository.findAllWithSkillAndUserByUserIds(targetUserIds)) {
            Long ownerId = us.getUser().getId();
            UserSkillDto dto = UserSkillDto.from(us);
            if (us.getSkillType() == SkillType.TEACH) {
                teachByUser.computeIfAbsent(ownerId, k -> new ArrayList<>()).add(dto);
            } else {
                learnByUser.computeIfAbsent(ownerId, k -> new ArrayList<>()).add(dto);
            }
        }

        Map<Long, Connection> connectionByPeer = indexConnectionsByPeer(currentUserId, targetUserIds);

        List<DiscoverUserDto> content = userPage.getContent().stream()
            .map(user -> toDiscoverUserDto(
                user,
                currentUserId,
                teachByUser.getOrDefault(user.getId(), List.of()),
                learnByUser.getOrDefault(user.getId(), List.of()),
                connectionByPeer.get(user.getId())
            ))
            .toList();

        return new PagedDiscoverResponse(
            content,
            userPage.getNumber(),
            userPage.getSize(),
            userPage.getTotalElements(),
            userPage.getTotalPages(),
            userPage.hasNext()
        );
    }

    private Map<Long, Connection> indexConnectionsByPeer(Long currentUserId, List<Long> targetUserIds) {
        Map<Long, Connection> result = new HashMap<>();
        for (Connection conn : connectionRepository.findBetweenUserAndTargets(currentUserId, targetUserIds)) {
            Long peerId = conn.getRequester().getId().equals(currentUserId)
                ? conn.getRecipient().getId()
                : conn.getRequester().getId();

            Connection existing = result.get(peerId);
            if (existing == null || priorityOf(conn.getStatus()) > priorityOf(existing.getStatus())) {
                result.put(peerId, conn);
            }
        }
        return result;
    }

    private int priorityOf(ConnectionStatus status) {
        return switch (status) {
            case ACCEPTED -> 3;
            case PENDING -> 2;
            case REJECTED -> 1;
        };
    }

    private DiscoverUserDto toDiscoverUserDto(
        User user,
        Long currentUserId,
        List<UserSkillDto> teachSkills,
        List<UserSkillDto> learnSkills,
        Connection connection
    ) {
        String connectionStatus = "NONE";
        Long connectionId = null;
        if (connection != null) {
            connectionId = connection.getId();
            connectionStatus = switch (connection.getStatus()) {
                case ACCEPTED -> "ACCEPTED";
                case REJECTED -> "REJECTED";
                case PENDING -> connection.getRequester().getId().equals(currentUserId)
                    ? "PENDING_SENT"
                    : "PENDING_RECEIVED";
            };
        }

        return new DiscoverUserDto(
            user.getId(),
            user.getFullName(),
            user.getAvatarEmoji(),
            user.getBio(),
            teachSkills,
            learnSkills,
            connectionStatus,
            connectionId
        );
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
}
