package com.skillswap.controller;

import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Basic health check endpoint to verify backend startup and active configuration.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final String aiProvider;

    public HealthController(@Value("${skillswap.ai.provider:local}") String aiProvider) {
        this.aiProvider = aiProvider;
    }

    @GetMapping
    public Map<String, Object> health() {
        return Map.of(
            "status", "UP",
            "service", "skillswap-backend",
            "javaVersion", System.getProperty("java.version"),
            "aiProvider", aiProvider,
            "timestamp", Instant.now().toString()
        );
    }
}
