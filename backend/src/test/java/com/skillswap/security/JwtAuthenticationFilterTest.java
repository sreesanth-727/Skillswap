package com.skillswap.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;

class JwtAuthenticationFilterTest {

    private static final String TEST_SECRET = "test-only-jwt-signing-secret-at-least-32-bytes";

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @SuppressWarnings("unchecked")
    void validBearerTokenPopulatesSecurityContext() throws ServletException, IOException {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        JwtService jwtService = new JwtService(properties);

        ObjectProvider<UserDetailsService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, provider);

        UserPrincipal user = new UserPrincipal(7L, "sneha@example.com", "Sneha", "hashed");
        String token = jwtService.generateToken(user);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/profile/me");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        assertEquals("sneha@example.com", auth.getName());
        UserPrincipal authenticatedPrincipal = (UserPrincipal) auth.getPrincipal();
        assertEquals(7L, authenticatedPrincipal.getId());
    }

    @Test
    @SuppressWarnings("unchecked")
    void invalidBearerTokenLeavesSecurityContextEmpty() throws ServletException, IOException {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        JwtService jwtService = new JwtService(properties);

        ObjectProvider<UserDetailsService> provider = mock(ObjectProvider.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, provider);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/profile/me");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
