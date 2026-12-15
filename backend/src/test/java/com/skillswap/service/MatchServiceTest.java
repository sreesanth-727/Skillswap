package com.skillswap.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillswap.ai.MatchType;
import com.skillswap.ai.RuleBasedSkillMatcher;
import com.skillswap.dto.MatchDto.PagedMatchResponse;
import com.skillswap.entity.Connection;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.Skill;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.User;
import com.skillswap.entity.UserSkill;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.AiMatchCacheRepository;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.repository.UserSkillRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class MatchServiceTest {

    private UserRepository userRepository;
    private UserSkillRepository userSkillRepository;
    private ConnectionRepository connectionRepository;
    private AiMatchCacheRepository aiMatchCacheRepository;
    private MatchService matchService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        userSkillRepository = mock(UserSkillRepository.class);
        connectionRepository = mock(ConnectionRepository.class);
        aiMatchCacheRepository = mock(AiMatchCacheRepository.class);

        matchService = new MatchService(
            userRepository,
            userSkillRepository,
            connectionRepository,
            aiMatchCacheRepository,
            new RuleBasedSkillMatcher()
        );
    }

    @Test
    void excludesConnectedUsersFiltersRanksAndPaginates() {
        User me = createUser(1L, "Current");
        User arun = createUser(2L, "Arun");
        User priya = createUser(3L, "Priya");
        User connectedPeer = createUser(4L, "Connected Peer");

        when(userRepository.findById(1L)).thenReturn(Optional.of(me));
        when(userRepository.findByIdNotOrderByFullNameAsc(1L))
            .thenReturn(List.of(arun, priya, connectedPeer));

        Connection existing = new Connection(me, connectedPeer, "Already connected");
        existing.setStatus(ConnectionStatus.ACCEPTED);
        when(connectionRepository.findAllForUser(1L)).thenReturn(List.of(existing));

        Skill python = createSkill(10L, "Python", "programming");
        Skill java = createSkill(11L, "Java", "programming");
        Skill design = createSkill(12L, "UI/UX Design", "design");

        when(userSkillRepository.findAllWithSkillAndUserByUserIds(List.of(1L, 2L, 3L)))
            .thenReturn(List.of(
                userSkill(100L, me, python, SkillType.TEACH, Proficiency.ADVANCED),
                userSkill(101L, me, java, SkillType.LEARN, Proficiency.INTERMEDIATE),
                userSkill(102L, arun, java, SkillType.TEACH, Proficiency.ADVANCED),
                userSkill(103L, arun, python, SkillType.LEARN, Proficiency.INTERMEDIATE),
                userSkill(104L, priya, design, SkillType.TEACH, Proficiency.ADVANCED),
                userSkill(105L, priya, python, SkillType.LEARN, Proficiency.BEGINNER)
            ));
        when(aiMatchCacheRepository.findByUserIdOrderByMatchScoreDesc(1L)).thenReturn(List.of());

        PagedMatchResponse page0 = matchService.findMatches(1L, null, null, 0, null, 0, 1);

        assertEquals(2L, page0.totalElements());
        assertEquals(2, page0.totalPages());
        assertTrue(page0.hasNext());
        assertEquals(1, page0.content().size());
        assertEquals(2L, page0.content().get(0).userId());
        assertEquals(MatchType.TWO_WAY, page0.content().get(0).matchType());
        assertEquals("local", page0.provider());

        verify(aiMatchCacheRepository).saveAll(anyList());

        PagedMatchResponse twoWayOnly = matchService.findMatches(
            1L, MatchType.TWO_WAY, "programming", 70, "arun", 0, 10
        );
        assertEquals(1, twoWayOnly.content().size());
        assertFalse(twoWayOnly.hasNext());
    }

    @Test
    void refreshMatchesClearsUserCacheBeforeRecomputing() {
        User me = createUser(1L, "Current");
        when(userRepository.findById(1L)).thenReturn(Optional.of(me));
        when(userRepository.findByIdNotOrderByFullNameAsc(1L)).thenReturn(List.of());
        when(connectionRepository.findAllForUser(1L)).thenReturn(List.of());

        PagedMatchResponse response = matchService.refreshMatches(1L, null, null, 0, null, 0, 12);

        verify(aiMatchCacheRepository).deleteByUserId(1L);
        assertTrue(response.content().isEmpty());
    }

    @Test
    void rejectsOutOfBoundsParameters() {
        ApiException badScore = assertThrows(
            ApiException.class,
            () -> matchService.findMatches(1L, null, null, 101, null, 0, 12)
        );
        assertEquals(HttpStatus.BAD_REQUEST, badScore.getStatus());

        ApiException badPage = assertThrows(
            ApiException.class,
            () -> matchService.findMatches(1L, null, null, 0, null, -1, 12)
        );
        assertEquals(HttpStatus.BAD_REQUEST, badPage.getStatus());

        ApiException badSize = assertThrows(
            ApiException.class,
            () -> matchService.findMatches(1L, null, null, 0, null, 0, 51)
        );
        assertEquals(HttpStatus.BAD_REQUEST, badSize.getStatus());
    }

    private User createUser(Long id, String name) {
        User u = new User(name, name.toLowerCase() + "@example.com", "hash");
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private Skill createSkill(Long id, String name, String category) {
        Skill s = new Skill(name, category);
        ReflectionTestUtils.setField(s, "id", id);
        return s;
    }

    private UserSkill userSkill(
        Long id,
        User user,
        Skill skill,
        SkillType type,
        Proficiency proficiency
    ) {
        UserSkill us = new UserSkill(user, skill, type, proficiency);
        ReflectionTestUtils.setField(us, "id", id);
        return us;
    }
}
