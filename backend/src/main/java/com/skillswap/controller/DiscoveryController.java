package com.skillswap.controller;

import com.skillswap.dto.DiscoverDto.PagedDiscoverResponse;
import com.skillswap.entity.Proficiency;
import com.skillswap.entity.SkillType;
import com.skillswap.exception.ApiException;
import com.skillswap.security.UserPrincipal;
import com.skillswap.service.DiscoveryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoint for discovering other SkillSwap users with search, filtering, and pagination.
 */
@RestController
@RequestMapping("/api/discover")
@Validated
public class DiscoveryController {

    private final DiscoveryService discoveryService;

    public DiscoveryController(DiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @GetMapping
    public ResponseEntity<PagedDiscoverResponse> discoverUsers(
        @AuthenticationPrincipal UserPrincipal principal,
        @RequestParam(name = "q", required = false) String query,
        @RequestParam(name = "category", required = false) String category,
        @RequestParam(name = "skillType", required = false) SkillType skillType,
        @RequestParam(name = "proficiency", required = false) Proficiency proficiency,
        @RequestParam(name = "page", defaultValue = "0")
        @Min(value = 0, message = "Page index must be 0 or greater") int page,
        @RequestParam(name = "size", defaultValue = "12")
        @Min(value = 1, message = "Page size must be at least 1")
        @Max(value = 50, message = "Page size must not exceed 50") int size
    ) {
        if (principal == null || principal.getId() == null) {
            throw ApiException.unauthorized("Authentication required");
        }
        return ResponseEntity.ok(
            discoveryService.discoverUsers(
                principal.getId(),
                query,
                category,
                skillType,
                proficiency,
                page,
                size
            )
        );
    }
}
