package com.skillswap.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Explicit CORS origins allowed during local development (no unrestricted wildcards).
 */
@ConfigurationProperties(prefix = "skillswap.cors")
public class CorsProperties {

    private List<String> allowedOrigins = List.of(
        "http://localhost:8080",
        "http://127.0.0.1:8080",
        "http://localhost:5500",
        "http://127.0.0.1:5500",
        "http://localhost:8081",
        "http://127.0.0.1:8081"
    );

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }
}
