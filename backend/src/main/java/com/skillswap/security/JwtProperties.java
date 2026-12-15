package com.skillswap.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for JWT signing and validation.
 * Secret must be supplied via the JWT_SECRET environment variable.
 */
@ConfigurationProperties(prefix = "skillswap.jwt")
public class JwtProperties {

    private String secret;
    private long expirationMs = 86_400_000L;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    public void setExpirationMs(long expirationMs) {
        this.expirationMs = expirationMs;
    }
}
