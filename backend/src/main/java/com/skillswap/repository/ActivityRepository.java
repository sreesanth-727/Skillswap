package com.skillswap.repository;

import com.skillswap.entity.Activity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityRepository extends JpaRepository<Activity, Long> {

    List<Activity> findTop20ByUserIdOrderByCreatedAtDesc(Long userId);
}
