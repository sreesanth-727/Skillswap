package com.skillswap.repository;

import com.skillswap.entity.AiMatchCache;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiMatchCacheRepository extends JpaRepository<AiMatchCache, Long> {

    List<AiMatchCache> findByUserIdOrderByMatchScoreDesc(Long userId);

    @Modifying
    @Query("DELETE FROM AiMatchCache c WHERE c.user.id = :userId OR c.matchedUser.id = :userId")
    void deleteByUserIdOrMatchedUserId(@Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM AiMatchCache c WHERE c.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);
}
