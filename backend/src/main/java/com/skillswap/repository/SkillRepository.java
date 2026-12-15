package com.skillswap.repository;

import com.skillswap.entity.Skill;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SkillRepository extends JpaRepository<Skill, Long> {

    Optional<Skill> findByNameIgnoreCase(String name);

    List<Skill> findAllByOrderByNameAsc();

    List<Skill> findByCategoryIgnoreCaseOrderByNameAsc(String category);

    @Query("""
        SELECT s FROM Skill s
        WHERE (:category IS NULL OR LOWER(s.category) = LOWER(:category))
          AND (:query IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%')))
        ORDER BY s.name ASC
        """)
    List<Skill> searchCatalog(
        @Param("query") String query,
        @Param("category") String category
    );
}
