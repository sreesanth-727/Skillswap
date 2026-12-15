package com.skillswap.security;

import com.nimbusds.jwt.JWTClaimsSet;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.ParseException;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Extracts and validates Bearer JWT tokens on incoming HTTP requests.
 * Registered exclusively inside {@code SecurityConfig} so Spring Boot does not auto-register it as a servlet filter.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final ObjectProvider<UserDetailsService> userDetailsServiceProvider;

    public JwtAuthenticationFilter(
        JwtService jwtService,
        ObjectProvider<UserDetailsService> userDetailsServiceProvider
    ) {
        this.jwtService = jwtService;
        this.userDetailsServiceProvider = userDetailsServiceProvider;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty() || SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Optional<JWTClaimsSet> verifiedClaims = jwtService.parseVerifiedClaims(token);
            if (verifiedClaims.isPresent()) {
                UserDetails principal = resolvePrincipal(verifiedClaims.get());
                if (principal != null) {
                    UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            principal.getAuthorities()
                        );
                    authentication.setDetails(
                        new WebAuthenticationDetailsSource().buildDetails(request)
                    );
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            }
        } catch (RuntimeException ex) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    private UserDetails resolvePrincipal(JWTClaimsSet claims) {
        String email = claims.getSubject();
        if (email == null || email.isBlank()) {
            return null;
        }

        UserDetailsService userDetailsService = userDetailsServiceProvider.getIfAvailable();
        if (userDetailsService != null) {
            return userDetailsService.loadUserByUsername(email);
        }

        Long userId = extractLongClaim(claims, "userId");
        String fullName = extractStringClaim(claims, "fullName");
        return new UserPrincipal(userId, email, fullName, null);
    }

    private Long extractLongClaim(JWTClaimsSet claims, String name) {
        try {
            return claims.getLongClaim(name);
        } catch (ParseException ex) {
            return null;
        }
    }

    private String extractStringClaim(JWTClaimsSet claims, String name) {
        try {
            return claims.getStringClaim(name);
        } catch (ParseException ex) {
            return null;
        }
    }
}
