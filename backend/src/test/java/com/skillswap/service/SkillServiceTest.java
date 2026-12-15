package com.skillswap.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class SkillServiceTest {

    private SkillRepository skillRepository;
    private UserSkillRepository userSkillRepository;
    private UserRepository userRepository;
    private ActivityRepository activityRepository;
    private AiMatchCacheRepository aiMatchCacheRepository;
    private SkillService skillService;

    @BeforeEach
    void setUp() {
        skillRepository = mock(SkillRepository.class);
        userSkillRepository = mock(UserSkillRepository.class);
        userRepository = mock(UserRepository.class);
        activityRepository = mock(ActivityRepository.class);
        aiMatchCacheRepository = mock(AiMatchCacheRepository.class);

        skillService = new SkillService(
            skillRepository,
            userSkillRepository,
            userRepository,
            activityRepository,
            aiMatchCacheRepository
        );
    }

    @Test
    void listCatalogNormalizesAllCategoryAndBlankQuery() {
        Skill java = new Skill("Java", "programming");
        ReflectionTestUtils.setField(java, "id", 1L);
        when(skillRepository.searchCatalog(null, null)).thenReturn(List.of(java));

        List<SkillCatalogDto> result = skillService.listCatalog("   ", "all");

        assertEquals(1, result.size());
        assertEquals("Java", result.get(0).name());
        verify(skillRepository).searchCatalog(null, null);
    }

    @Test
    void getMySkillsPartitionsTeachAndLearnLists() {
        User user = createUser(5L, "Arun");
        Skill java = createSkill(1L, "Java", "programming");
        Skill react = createSkill(2L, "React", "programming");

        UserSkill teach = new UserSkill(user, java, SkillType.TEACH, Proficiency.ADVANCED);
        ReflectionTestUtils.setField(teach, "id", 10L);
        UserSkill learn = new UserSkill(user, react, SkillType.LEARN, Proficiency.BEGINNER);
        ReflectionTestUtils.setField(learn, "id", 11L);

        when(userSkillRepository.findByUserIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(teach, learn));

        MySkillsResponse response = skillService.getMySkills(5L);

        assertEquals(1, response.teachSkills().size());
        assertEquals("Java", response.teachSkills().get(0).name());
        assertEquals(1, response.learnSkills().size());
        assertEquals("React", response.learnSkills().get(0).name());
    }

    @Test
    void addUserSkillCreatesCatalogSkillWhenMissingAndDefaultsProficiency() {
        User user = createUser(5L, "Arun");
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(skillRepository.findByNameIgnoreCase("Rust")).thenReturn(Optional.empty());
        when(skillRepository.save(any(Skill.class))).thenAnswer(inv -> {
            Skill s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "id", 99L);
            return s;
        });
        when(userSkillRepository.existsByUserIdAndSkillIdAndSkillType(5L, 99L, SkillType.LEARN))
            .thenReturn(false);
        when(userSkillRepository.save(any(UserSkill.class))).thenAnswer(inv -> {
            UserSkill us = inv.getArgument(0);
            ReflectionTestUtils.setField(us, "id", 200L);
            return us;
        });

        UserSkillDto dto = skillService.addUserSkill(
            5L,
            new AddUserSkillRequest("  Rust ", "Programming", SkillType.LEARN, null)
        );

        assertEquals(200L, dto.id());
        assertEquals("Rust", dto.name());
        assertEquals("programming", dto.category());
        assertEquals(Proficiency.INTERMEDIATE, dto.proficiency());
        verify(activityRepository).save(any(Activity.class));
    }

    @Test
    void addUserSkillRejectsDuplicateEntryWithConflict() {
        User user = createUser(5L, "Arun");
        Skill python = createSkill(2L, "Python", "programming");

        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(skillRepository.findByNameIgnoreCase("Python")).thenReturn(Optional.of(python));
        when(userSkillRepository.existsByUserIdAndSkillIdAndSkillType(5L, 2L, SkillType.TEACH))
            .thenReturn(true);

        ApiException ex = assertThrows(
            ApiException.class,
            () -> skillService.addUserSkill(
                5L,
                new AddUserSkillRequest("Python", "programming", SkillType.TEACH, Proficiency.ADVANCED)
            )
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verify(userSkillRepository, never()).save(any(UserSkill.class));
    }

    @Test
    void updateUserSkillEnforcesOwnership() {
        User otherOwner = createUser(99L, "Other");
        Skill java = createSkill(1L, "Java", "programming");
        UserSkill otherSkill = new UserSkill(otherOwner, java, SkillType.TEACH, Proficiency.BEGINNER);
        ReflectionTestUtils.setField(otherSkill, "id", 50L);

        when(userSkillRepository.findWithUserAndSkillById(50L)).thenReturn(Optional.of(otherSkill));

        ApiException ex = assertThrows(
            ApiException.class,
            () -> skillService.updateUserSkill(
                5L,
                50L,
                new UpdateUserSkillRequest(Proficiency.ADVANCED, null)
            )
        );

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(userSkillRepository, never()).save(any(UserSkill.class));
    }

    @Test
    void deleteUserSkillDeletesOwnedEntryAndLogsActivity() {
        User owner = createUser(5L, "Arun");
        Skill java = createSkill(1L, "Java", "programming");
        UserSkill owned = new UserSkill(owner, java, SkillType.TEACH, Proficiency.ADVANCED);
        ReflectionTestUtils.setField(owned, "id", 50L);

        when(userSkillRepository.findWithUserAndSkillById(50L)).thenReturn(Optional.of(owned));

        skillService.deleteUserSkill(5L, 50L);

        verify(userSkillRepository).delete(owned);
        verify(activityRepository).save(any(Activity.class));
        verify(aiMatchCacheRepository).deleteByUserIdOrMatchedUserId(5L);
    }

    private User createUser(Long id, String name) {
        User user = new User(name, name.toLowerCase() + "@example.com", "hashed");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Skill createSkill(Long id, String name, String category) {
        Skill skill = new Skill(name, category);
        ReflectionTestUtils.setField(skill, "id", id);
        return skill;
    }
}
