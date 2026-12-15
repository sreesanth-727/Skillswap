package com.skillswap.controller;

import com.skillswap.dto.ConnectionDto.ConnectionItemDto;
import com.skillswap.dto.ConnectionDto.ConnectionsOverviewDto;
import com.skillswap.dto.ConnectionDto.CreateConnectionRequest;
import com.skillswap.dto.ConnectionDto.RespondConnectionRequest;
import com.skillswap.exception.ApiException;
import com.skillswap.security.UserPrincipal;
import com.skillswap.service.ConnectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for creating, listing, inspecting, accepting, and rejecting connection requests.
 */
@RestController
@RequestMapping("/api/connections")
public class ConnectionController {

    private final ConnectionService connectionService;

    public ConnectionController(ConnectionService connectionService) {
        this.connectionService = connectionService;
    }

    @PostMapping
    public ResponseEntity<ConnectionItemDto> createConnection(
        @AuthenticationPrincipal UserPrincipal principal,
        @Valid @RequestBody CreateConnectionRequest request
    ) {
        ConnectionItemDto created = connectionService.createConnection(
            requireUserId(principal),
            request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<ConnectionsOverviewDto> listConnections(
        @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(connectionService.listConnections(requireUserId(principal)));
    }

    @GetMapping("/{connectionId}")
    public ResponseEntity<ConnectionItemDto> getConnection(
        @AuthenticationPrincipal UserPrincipal principal,
        @PathVariable Long connectionId
    ) {
        return ResponseEntity.ok(
            connectionService.getConnection(requireUserId(principal), connectionId)
        );
    }

    @PatchMapping("/{connectionId}")
    public ResponseEntity<ConnectionItemDto> respondToConnection(
        @AuthenticationPrincipal UserPrincipal principal,
        @PathVariable Long connectionId,
        @Valid @RequestBody RespondConnectionRequest request
    ) {
        return ResponseEntity.ok(
            connectionService.respondToConnection(requireUserId(principal), connectionId, request)
        );
    }

    private Long requireUserId(UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            throw ApiException.unauthorized("Authentication required");
        }
        return principal.getId();
    }
}
