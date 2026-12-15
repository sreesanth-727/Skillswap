package com.skillswap.controller;

import com.skillswap.dto.SkillDto.AddUserSkillRequest;
import com.skillswap.dto.SkillDto.MySkillsResponse;
import com.skillswap.dto.SkillDto.SkillCatalogDto;
import com.skillswap.dto.SkillDto.UpdateUserSkillRequest;
import com.skillswap.dto.SkillDto.UserSkillDto;
import com.skillswap.exception.ApiException;
import com.skillswap.security.UserPrincipal;
import com.skillswap.service.SkillService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for listing the skill catalog and managing the authenticated user's teach/learn skills.
 */
@RestController
@RequestMapping("/api/skills")
public class SkillController {

    private final SkillService skillService;

    public SkillController(SkillService skillService) {
        this.skillService = skillService;
    }

    @GetMapping
    public ResponseEntity<List<SkillCatalogDto>> listCatalog(
        @RequestParam(name = "q", required = false) String query,
        @RequestParam(name = "category", required = false) String category
    ) {
        return ResponseEntity.ok(skillService.listCatalog(query, category));
    }

    @GetMapping("/me")
    public ResponseEntity<MySkillsResponse> getMySkills(
        @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(skillService.getMySkills(requireUserId(principal)));
    }

    @PostMapping("/me")
    public ResponseEntity<UserSkillDto> addUserSkill(
        @AuthenticationPrincipal UserPrincipal principal,
        @Valid @RequestBody AddUserSkillRequest request
    ) {
        UserSkillDto created = skillService.addUserSkill(requireUserId(principal), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/me/{userSkillId}")
    public ResponseEntity<UserSkillDto> updateUserSkill(
        @AuthenticationPrincipal UserPrincipal principal,
        @PathVariable Long userSkillId,
        @Valid @RequestBody UpdateUserSkillRequest request
    ) {
        return ResponseEntity.ok(
            skillService.updateUserSkill(requireUserId(principal), userSkillId, request)
        );
    }

    @DeleteMapping("/me/{userSkillId}")
    public ResponseEntity<Void> deleteUserSkill(
        @AuthenticationPrincipal UserPrincipal principal,
        @PathVariable Long userSkillId
    ) {
        skillService.deleteUserSkill(requireUserId(principal), userSkillId);
        return ResponseEntity.noContent().build();
    }

    private Long requireUserId(UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            throw ApiException.unauthorized("Authentication required");
        }
        return principal.getId();
    }
}
