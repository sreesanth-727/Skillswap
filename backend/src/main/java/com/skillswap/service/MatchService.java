package com.skillswap.service;

import com.skillswap.ai.MatchType;
import com.skillswap.ai.SkillMatcherStrategy;
import com.skillswap.ai.SkillMatcherStrategy.MatchContext;
import com.skillswap.ai.SkillMatcherStrategy.MatchedCandidate;
import com.skillswap.ai.SkillMatcherStrategy.SkillEntry;
import com.skillswap.ai.SkillMatcherStrategy.UserSnapshot;
import com.skillswap.dto.MatchDto.MatchUserDto;
import com.skillswap.dto.MatchDto.PagedMatchResponse;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.entity.AiMatchCache;
import com.skillswap.entity.Connection;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.User;
import com.skillswap.entity.UserSkill;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.AiMatchCacheRepository;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.repository.UserSkillRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates AI-powered skill matching, connection-based candidate filtering,
 * cache synchronization in {@code ai_match_cache}, filtering, and pagination.
 */
@Service
public class MatchService {

    private static final int MAX_PAGE_SIZE = 50;

    private final UserRepository userRepository;
    private final UserSkillRepository userSkillRepository;
    private final ConnectionRepository connectionRepository;
    private final AiMatchCacheRepository aiMatchCacheRepository;
    private final SkillMatcherStrategy matcherStrategy;

    public MatchService(
        UserRepository userRepository,
        UserSkillRepository userSkillRepository,
        ConnectionRepository connectionRepository,
        AiMatchCacheRepository aiMatchCacheRepository,
        SkillMatcherStrategy matcherStrategy
    ) {
        this.userRepository = userRepository;
        this.userSkillRepository = userSkillRepository;
        this.connectionRepository = connectionRepository;
        this.aiMatchCacheRepository = aiMatchCacheRepository;
        this.matcherStrategy = matcherStrategy;
    }

    @Transactional
    public PagedMatchResponse findMatches(
        Long currentUserId,
        MatchType matchTypeFilter,
        String categoryFilter,
        int minScore,
        String query,
        int page,
        int size
    ) {
        validateQueryBounds(minScore, page, size);

        User currentUser = userRepository.findById(currentUserId)
            .orElseThrow(() -> ApiException.unauthorized("Authentication required"));

        List<User> otherUsers = userRepository.findByIdNotOrderByFullNameAsc(currentUserId);
        Set<Long> excludedUserIds = collectExcludedPeerIds(currentUserId);

        List<User> eligibleCandidates = otherUsers.stream()
            .filter(u -> !excludedUserIds.contains(u.getId()))
            .toList();

        if (eligibleCandidates.isEmpty()) {
            return emptyPage(page, size, 0, 0);
        }

        List<Long> allUserIds = new ArrayList<>(eligibleCandidates.size() + 1);
        allUserIds.add(currentUserId);
        Map<Long, User> candidateMap = new HashMap<>();
        for (User candidate : eligibleCandidates) {
            allUserIds.add(candidate.getId());
            candidateMap.put(candidate.getId(), candidate);
        }

        Map<Long, List<SkillEntry>> teachByUser = new HashMap<>();
        Map<Long, List<SkillEntry>> learnByUser = new HashMap<>();
        for (UserSkill us : userSkillRepository.findAllWithSkillAndUserByUserIds(allUserIds)) {
            Long ownerId = us.getUser().getId();
            SkillEntry entry = SkillEntry.from(UserSkillDto.from(us));
            if (us.getSkillType() == SkillType.TEACH) {
                teachByUser.computeIfAbsent(ownerId, k -> new ArrayList<>()).add(entry);
            } else {
                learnByUser.computeIfAbsent(ownerId, k -> new ArrayList<>()).add(entry);
            }
        }

        List<SkillEntry> myTeach = teachByUser.getOrDefault(currentUserId, List.of());
        List<SkillEntry> myLearn = learnByUser.getOrDefault(currentUserId, List.of());
        if (myTeach.isEmpty() && myLearn.isEmpty()) {
            return emptyPage(page, size, 0, 0);
        }

        UserSnapshot currentSnapshot = toSnapshot(currentUser, myTeach, myLearn);
        List<UserSnapshot> candidateSnapshots = eligibleCandidates.stream()
            .map(c -> toSnapshot(
                c,
                teachByUser.getOrDefault(c.getId(), List.of()),
                learnByUser.getOrDefault(c.getId(), List.of())
            ))
            .filter(s -> !s.teachSkills().isEmpty() || !s.learnSkills().isEmpty())
            .toList();

        List<MatchedCandidate> rankedMatches = matcherStrategy.matchCandidates(
            new MatchContext(currentSnapshot, candidateSnapshots)
        );

        syncMatchCache(currentUser, candidateMap, rankedMatches);

        String normalizedCategory = normalizeCategoryFilter(categoryFilter);
        String normalizedQuery = normalizeBlankToNull(query);

        List<MatchedCandidate> filtered = rankedMatches.stream()
            .filter(m -> matchTypeFilter == null || m.matchType() == matchTypeFilter)
            .filter(m -> m.matchScore() >= minScore)
            .filter(m -> matchesCategory(m, normalizedCategory))
            .filter(m -> matchesQuery(m, normalizedQuery))
            .toList();

        return paginate(filtered, page, size, myTeach.size(), myLearn.size());
    }

    @Transactional
    public PagedMatchResponse refreshMatches(
        Long currentUserId,
        MatchType matchTypeFilter,
        String categoryFilter,
        int minScore,
        String query,
        int page,
        int size
    ) {
        aiMatchCacheRepository.deleteByUserId(currentUserId);
        return findMatches(
            currentUserId,
            matchTypeFilter,
            categoryFilter,
            minScore,
            query,
            page,
            size
        );
    }

    private void syncMatchCache(
        User currentUser,
        Map<Long, User> candidateMap,
        List<MatchedCandidate> rankedMatches
    ) {
        List<AiMatchCache> existingEntries =
            aiMatchCacheRepository.findByUserIdOrderByMatchScoreDesc(currentUser.getId());

        Map<Long, AiMatchCache> existingByTarget = new HashMap<>();
        for (AiMatchCache cache : existingEntries) {
            existingByTarget.put(cache.getMatchedUser().getId(), cache);
        }

        Set<Long> activeMatchedIds = new HashSet<>();
        List<AiMatchCache> toSave = new ArrayList<>();

        for (MatchedCandidate match : rankedMatches) {
            Long targetId = match.candidate().userId();
            activeMatchedIds.add(targetId);
            AiMatchCache entry = existingByTarget.get(targetId);
            if (entry == null) {
                User targetUser = candidateMap.get(targetId);
                if (targetUser != null) {
                    toSave.add(new AiMatchCache(
                        currentUser,
                        targetUser,
                        match.matchScore(),
                        match.matchType().name(),
                        match.explanation(),
                        match.provider()
                    ));
                }
            } else {
                entry.setMatchScore(match.matchScore());
                entry.setMatchType(match.matchType().name());
                entry.setAiReason(match.explanation());
                entry.setProvider(match.provider());
                toSave.add(entry);
            }
        }

        List<AiMatchCache> stale = existingEntries.stream()
            .filter(c -> !activeMatchedIds.contains(c.getMatchedUser().getId()))
            .toList();

        if (!stale.isEmpty()) {
            aiMatchCacheRepository.deleteAll(stale);
        }
        if (!toSave.isEmpty()) {
            aiMatchCacheRepository.saveAll(toSave);
        }
    }

    private Set<Long> collectExcludedPeerIds(Long currentUserId) {
        Set<Long> excluded = new HashSet<>();
        for (Connection conn : connectionRepository.findAllForUser(currentUserId)) {
            Long peerId = conn.getRequester().getId().equals(currentUserId)
                ? conn.getRecipient().getId()
                : conn.getRequester().getId();
            excluded.add(peerId);
        }
        return excluded;
    }

    private UserSnapshot toSnapshot(User user, List<SkillEntry> teach, List<SkillEntry> learn) {
        return new UserSnapshot(
            user.getId(),
            user.getFullName(),
            user.getAvatarEmoji(),
            user.getBio(),
            teach,
            learn
        );
    }

    private boolean matchesCategory(MatchedCandidate match, String normalizedCategory) {
        if (normalizedCategory == null) {
            return true;
        }
        UserSnapshot c = match.candidate();
        return hasCategory(c.teachSkills(), normalizedCategory)
            || hasCategory(c.learnSkills(), normalizedCategory);
    }

    private boolean hasCategory(List<SkillEntry> skills, String normalizedCategory) {
        return skills.stream().anyMatch(
            s -> s.category() != null && s.category().equalsIgnoreCase(normalizedCategory)
        );
    }

    private boolean matchesQuery(MatchedCandidate match, String normalizedQuery) {
        if (normalizedQuery == null) {
            return true;
        }
        String needle = normalizedQuery.toLowerCase(Locale.ROOT);
        UserSnapshot c = match.candidate();
        if (c.fullName().toLowerCase(Locale.ROOT).contains(needle)) {
            return true;
        }
        return containsSkillName(c.teachSkills(), needle) || containsSkillName(c.learnSkills(), needle);
    }

    private boolean containsSkillName(List<SkillEntry> skills, String needle) {
        return skills.stream().anyMatch(
            s -> s.name() != null && s.name().toLowerCase(Locale.ROOT).contains(needle)
        );
    }

    private PagedMatchResponse paginate(
        List<MatchedCandidate> filtered,
        int page,
        int size,
        int myTeachCount,
        int myLearnCount
    ) {
        long totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        int fromIndex = page * size;
        if (fromIndex >= filtered.size()) {
            return new PagedMatchResponse(
                List.of(),
                page,
                size,
                totalElements,
                totalPages,
                false,
                matcherStrategy.providerName(),
                myTeachCount,
                myLearnCount
            );
        }

        int toIndex = Math.min(fromIndex + size, filtered.size());
        List<MatchUserDto> content = filtered.subList(fromIndex, toIndex).stream()
            .map(this::toMatchUserDto)
            .toList();

        return new PagedMatchResponse(
            content,
            page,
            size,
            totalElements,
            totalPages,
            page + 1 < totalPages,
            matcherStrategy.providerName(),
            myTeachCount,
            myLearnCount
        );
    }

    private MatchUserDto toMatchUserDto(MatchedCandidate match) {
        UserSnapshot candidate = match.candidate();
        List<UserSkillDto> teachDtos = candidate.teachSkills().stream()
            .map(SkillEntry::originalDto)
            .toList();
        List<UserSkillDto> learnDtos = candidate.learnSkills().stream()
            .map(SkillEntry::originalDto)
            .toList();

        return new MatchUserDto(
            candidate.userId(),
            candidate.fullName(),
            candidate.avatarEmoji(),
            candidate.bio(),
            match.matchScore(),
            match.matchType(),
            match.explanation(),
            match.provider(),
            match.matchedSkillsYouLearn(),
            match.matchedSkillsYouTeach(),
            teachDtos,
            learnDtos,
            "NONE"
        );
    }

    private PagedMatchResponse emptyPage(int page, int size, int myTeachCount, int myLearnCount) {
        return new PagedMatchResponse(
            List.of(),
            page,
            size,
            0L,
            0,
            false,
            matcherStrategy.providerName(),
            myTeachCount,
            myLearnCount
        );
    }

    private void validateQueryBounds(int minScore, int page, int size) {
        if (minScore < 0 || minScore > 100) {
            throw ApiException.badRequest("Minimum score must be between 0 and 100");
        }
        if (page < 0) {
            throw ApiException.badRequest("Page index must be 0 or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw ApiException.badRequest("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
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
