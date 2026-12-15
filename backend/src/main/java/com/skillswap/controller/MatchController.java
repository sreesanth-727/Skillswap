package com.skillswap.controller;

import com.skillswap.ai.MatchType;
import com.skillswap.dto.MatchDto.PagedMatchResponse;
import com.skillswap.exception.ApiException;
import com.skillswap.security.UserPrincipal;
import com.skillswap.service.MatchService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated REST endpoints for AI-powered skill match discovery and refresh.
 */
@RestController
@RequestMapping("/api/matches")
@Validated
public class MatchController {

    private final MatchService matchService;

    public MatchController(MatchService matchService) {
        this.matchService = matchService;
    }

    @GetMapping
    public ResponseEntity<PagedMatchResponse> getMatches(
        @AuthenticationPrincipal UserPrincipal principal,
        @RequestParam(name = "matchType", required = false) MatchType matchType,
        @RequestParam(name = "category", required = false) String category,
        @RequestParam(name = "minScore", defaultValue = "0")
        @Min(value = 0, message = "Minimum score must be at least 0")
        @Max(value = 100, message = "Minimum score must not exceed 100") int minScore,
        @RequestParam(name = "q", required = false) String query,
        @RequestParam(name = "page", defaultValue = "0")
        @Min(value = 0, message = "Page index must be 0 or greater") int page,
        @RequestParam(name = "size", defaultValue = "12")
        @Min(value = 1, message = "Page size must be at least 1")
        @Max(value = 50, message = "Page size must not exceed 50") int size
    ) {
        return ResponseEntity.ok(
            matchService.findMatches(
                requireUserId(principal),
                matchType,
                category,
                minScore,
                query,
                page,
                size
            )
        );
    }

    @PostMapping("/refresh")
    public ResponseEntity<PagedMatchResponse> refreshMatches(
        @AuthenticationPrincipal UserPrincipal principal,
        @RequestParam(name = "matchType", required = false) MatchType matchType,
        @RequestParam(name = "category", required = false) String category,
        @RequestParam(name = "minScore", defaultValue = "0")
        @Min(value = 0, message = "Minimum score must be at least 0")
        @Max(value = 100, message = "Minimum score must not exceed 100") int minScore,
        @RequestParam(name = "q", required = false) String query,
        @RequestParam(name = "page", defaultValue = "0")
        @Min(value = 0, message = "Page index must be 0 or greater") int page,
        @RequestParam(name = "size", defaultValue = "12")
        @Min(value = 1, message = "Page size must be at least 1")
        @Max(value = 50, message = "Page size must not exceed 50") int size
    ) {
        return ResponseEntity.ok(
            matchService.refreshMatches(
                requireUserId(principal),
                matchType,
                category,
                minScore,
                query,
                page,
                size
            )
        );
    }

    private Long requireUserId(UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            throw ApiException.unauthorized("Authentication required");
        }
        return principal.getId();
    }
}
