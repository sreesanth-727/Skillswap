package com.skillswap.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillswap.dto.DiscoverDto.PagedDiscoverResponse;
import com.skillswap.entity.Connection;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.Skill;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.User;
import com.skillswap.entity.UserSkill;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import com.skillswap.repository.UserSkillRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class DiscoveryServiceTest {

    private UserRepository userRepository;
    private UserSkillRepository userSkillRepository;
    private ConnectionRepository connectionRepository;
    private DiscoveryService discoveryService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        userSkillRepository = mock(UserSkillRepository.class);
        connectionRepository = mock(ConnectionRepository.class);
        discoveryService = new DiscoveryService(
            userRepository,
            userSkillRepository,
            connectionRepository
        );
    }

    @Test
    void discoverUsersBatchesSkillsAndConnectionsWithoutNPlusOne() {
        User current = createUser(1L, "Current");
        User arun = createUser(2L, "Arun Kumar");
        User priya = createUser(3L, "Priya");

        Page<User> page = new PageImpl<>(List.of(arun, priya), PageRequest.of(0, 2), 4);
        when(userRepository.discoverUsers(
            eq(1L), eq("py"), eq("programming"), eq(SkillType.TEACH), eq(Proficiency.INTERMEDIATE), any()
        )).thenReturn(page);

        Skill python = createSkill(10L, "Python", "programming");
        Skill java = createSkill(11L, "Java", "programming");
        UserSkill arunTeach = new UserSkill(arun, python, SkillType.TEACH, Proficiency.INTERMEDIATE);
        ReflectionTestUtils.setField(arunTeach, "id", 100L);
        UserSkill priyaLearn = new UserSkill(priya, java, SkillType.LEARN, Proficiency.BEGINNER);
        ReflectionTestUtils.setField(priyaLearn, "id", 101L);

        when(userSkillRepository.findAllWithSkillAndUserByUserIds(List.of(2L, 3L)))
            .thenReturn(List.of(arunTeach, priyaLearn));

        Connection pendingSent = new Connection(current, arun, "Hi Arun");
        ReflectionTestUtils.setField(pendingSent, "id", 500L);
        pendingSent.setStatus(ConnectionStatus.PENDING);

        when(connectionRepository.findBetweenUserAndTargets(1L, List.of(2L, 3L)))
            .thenReturn(List.of(pendingSent));

        PagedDiscoverResponse result = discoveryService.discoverUsers(
            1L, " py ", "PROGRAMMING", SkillType.TEACH, Proficiency.INTERMEDIATE, 0, 2
        );

        assertEquals(2, result.content().size());
        assertEquals(0, result.page());
        assertEquals(2, result.size());
        assertEquals(4, result.totalElements());
        assertEquals(2, result.totalPages());
        assertTrue(result.hasNext());

        assertEquals("PENDING_SENT", result.content().get(0).connectionStatus());
        assertEquals(500L, result.content().get(0).connectionId());
        assertEquals("Python", result.content().get(0).teachSkills().get(0).name());

        assertEquals("NONE", result.content().get(1).connectionStatus());
        assertNull(result.content().get(1).connectionId());
        assertEquals("Java", result.content().get(1).learnSkills().get(0).name());

        verify(userSkillRepository).findAllWithSkillAndUserByUserIds(List.of(2L, 3L));
        verify(connectionRepository).findBetweenUserAndTargets(1L, List.of(2L, 3L));
    }

    @Test
    void emptyDiscoveryPageSkipsBatchQueries() {
        when(userRepository.discoverUsers(eq(1L), eq(null), eq(null), eq(null), eq(null), any()))
            .thenReturn(Page.empty(PageRequest.of(0, 12)));

        PagedDiscoverResponse response = discoveryService.discoverUsers(1L, "  ", "all", null, null, 0, 12);

        assertTrue(response.content().isEmpty());
        assertFalse(response.hasNext());
        verify(userSkillRepository, never()).findAllWithSkillAndUserByUserIds(any());
        verify(connectionRepository, never()).findBetweenUserAndTargets(any(), any());
    }

    @Test
    void invalidPaginationThrowsBadRequest() {
        ApiException negPage = assertThrows(
            ApiException.class,
            () -> discoveryService.discoverUsers(1L, null, null, null, null, -1, 10)
        );
        assertEquals(HttpStatus.BAD_REQUEST, negPage.getStatus());

        ApiException tooLarge = assertThrows(
            ApiException.class,
            () -> discoveryService.discoverUsers(1L, null, null, null, null, 0, 51)
        );
        assertEquals(HttpStatus.BAD_REQUEST, tooLarge.getStatus());
    }

    private User createUser(Long id, String name) {
        User user = new User(name, name.toLowerCase().replace(" ", "") + "@example.com", "hashed");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Skill createSkill(Long id, String name, String category) {
        Skill skill = new Skill(name, category);
        ReflectionTestUtils.setField(skill, "id", id);
        return skill;
    }
}
