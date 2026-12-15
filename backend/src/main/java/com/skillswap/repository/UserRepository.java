package com.skillswap.repository;

import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import com.skillswap.entity.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByIdNotOrderByFullNameAsc(Long excludeUserId);

    @Query(
        value = """
            SELECT u FROM User u
            WHERE u.id <> :currentUserId
              AND (
                (:query IS NULL AND :category IS NULL AND :skillType IS NULL AND :proficiency IS NULL)
                OR (:category IS NULL AND :skillType IS NULL AND :proficiency IS NULL AND (
                    LOWER(u.fullName) LIKE LOWER(CONCAT('%', :query, '%'))
                    OR EXISTS (
                        SELECT 1 FROM UserSkill us
                        JOIN us.skill s
                        WHERE us.user.id = u.id
                          AND LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
                    )
                ))
                OR (
                    (:category IS NOT NULL OR :skillType IS NOT NULL OR :proficiency IS NOT NULL)
                    AND EXISTS (
                        SELECT 1 FROM UserSkill us
                        JOIN us.skill s
                        WHERE us.user.id = u.id
                          AND (:category IS NULL OR LOWER(s.category) = LOWER(:category))
                          AND (:skillType IS NULL OR us.skillType = :skillType)
                          AND (:proficiency IS NULL OR us.proficiency = :proficiency)
                          AND (:query IS NULL
                               OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :query, '%'))
                               OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%')))
                    )
                )
              )
            ORDER BY u.fullName ASC
            """,
        countQuery = """
            SELECT COUNT(u) FROM User u
            WHERE u.id <> :currentUserId
              AND (
                (:query IS NULL AND :category IS NULL AND :skillType IS NULL AND :proficiency IS NULL)
                OR (:category IS NULL AND :skillType IS NULL AND :proficiency IS NULL AND (
                    LOWER(u.fullName) LIKE LOWER(CONCAT('%', :query, '%'))
                    OR EXISTS (
                        SELECT 1 FROM UserSkill us
                        JOIN us.skill s
                        WHERE us.user.id = u.id
                          AND LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
                    )
                ))
                OR (
                    (:category IS NOT NULL OR :skillType IS NOT NULL OR :proficiency IS NOT NULL)
                    AND EXISTS (
                        SELECT 1 FROM UserSkill us
                        JOIN us.skill s
                        WHERE us.user.id = u.id
                          AND (:category IS NULL OR LOWER(s.category) = LOWER(:category))
                          AND (:skillType IS NULL OR us.skillType = :skillType)
                          AND (:proficiency IS NULL OR us.proficiency = :proficiency)
                          AND (:query IS NULL
                               OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :query, '%'))
                               OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%')))
                    )
                )
              )
            """
    )
    Page<User> discoverUsers(
        @Param("currentUserId") Long currentUserId,
        @Param("query") String query,
        @Param("category") String category,
        @Param("skillType") SkillType skillType,
        @Param("proficiency") Proficiency proficiency,
        Pageable pageable
    );
}
