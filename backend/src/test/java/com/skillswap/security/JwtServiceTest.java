package com.skillswap.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jwt.JWTClaimsSet;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String TEST_SECRET = "test-only-jwt-signing-secret-at-least-32-bytes";

    @Test
    void generateAndVerifyTokenSucceeds() throws ParseException {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        properties.setExpirationMs(3_600_000L);

        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-15T18:00:00Z"), ZoneOffset.UTC);
        JwtService jwtService = new JwtService(properties, fixedClock);

        UserPrincipal principal = new UserPrincipal(42L, "arun@example.com", "Arun Kumar", "hashed");
        String token = jwtService.generateToken(principal);

        assertNotNull(token);
        Optional<JWTClaimsSet> claimsOpt = jwtService.parseVerifiedClaims(token);
        assertTrue(claimsOpt.isPresent());
        JWTClaimsSet claims = claimsOpt.get();
        assertEquals("arun@example.com", claims.getSubject());
        assertEquals(42L, claims.getLongClaim("userId"));
        assertEquals("Arun Kumar", claims.getStringClaim("fullName"));
        assertTrue(jwtService.isTokenValid(token, principal));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        properties.setExpirationMs(60_000L);

        Instant issuedAt = Instant.parse("2026-12-15T18:00:00Z");
        JwtService issuer = new JwtService(properties, Clock.fixed(issuedAt, ZoneOffset.UTC));
        UserPrincipal principal = new UserPrincipal(1L, "priya@example.com", "Priya", "hashed");
        String token = issuer.generateToken(principal);

        JwtService verifierAfterExpiry = new JwtService(
            properties,
            Clock.fixed(issuedAt.plusSeconds(120), ZoneOffset.UTC)
        );
        assertTrue(verifierAfterExpiry.parseVerifiedClaims(token).isEmpty());
        assertFalse(verifierAfterExpiry.isTokenValid(token, principal));
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);

        JwtService jwtService = new JwtService(properties);
        UserPrincipal principal = new UserPrincipal(1L, "rahul@example.com", "Rahul", "hashed");
        String token = jwtService.generateToken(principal);

        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertTrue(jwtService.parseVerifiedClaims(tampered).isEmpty());
    }

    @Test
    void missingOrShortSecretThrowsWithoutExposingSecret() {
        JwtProperties emptyProps = new JwtProperties();
        JwtService emptyService = new JwtService(emptyProps);
        UserPrincipal principal = new UserPrincipal(1L, "user@example.com", "User", "hashed");

        assertThrows(IllegalStateException.class, () -> emptyService.generateToken(principal));

        JwtProperties shortProps = new JwtProperties();
        shortProps.setSecret("too-short-secret");
        JwtService shortService = new JwtService(shortProps);

        assertThrows(IllegalStateException.class, () -> shortService.generateToken(principal));
    }
}
