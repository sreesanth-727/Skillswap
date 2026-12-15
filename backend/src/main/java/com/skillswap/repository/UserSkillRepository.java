package com.skillswap.repository;

import com.skillswap.entity.SkillType;
import com.skillswap.entity.UserSkill;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSkillRepository extends JpaRepository<UserSkill, Long> {

    @EntityGraph(attributePaths = {"skill"})
    List<UserSkill> findByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"skill"})
    List<UserSkill> findByUserIdAndSkillTypeOrderBySkillNameAsc(Long userId, SkillType skillType);

    @Query("""
        SELECT us FROM UserSkill us
        JOIN FETCH us.skill
        JOIN FETCH us.user
        WHERE us.user.id IN :userIds
        """)
    List<UserSkill> findAllWithSkillAndUserByUserIds(@Param("userIds") Collection<Long> userIds);

    boolean existsByUserIdAndSkillIdAndSkillType(Long userId, Long skillId, SkillType skillType);

    @EntityGraph(attributePaths = {"skill"})
    Optional<UserSkill> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"skill", "user"})
    Optional<UserSkill> findWithUserAndSkillById(Long id);

    long countByUserIdAndSkillType(Long userId, SkillType skillType);
}
