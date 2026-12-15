package com.skillswap.dto;

import com.skillswap.entity.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * Request and response DTOs for authentication endpoints.
 * Password hashes are never included in response payloads.
 */
public final class AuthDto {

    private AuthDto() {
    }

    public record RegisterRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Please provide a valid email address")
        @Size(max = 190, message = "Email must not exceed 190 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 6, max = 100, message = "Password must be between 6 and 100 characters")
        String password
    ) {
    }

    public record LoginRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Please provide a valid email address")
        String email,

        @NotBlank(message = "Password is required")
        String password
    ) {
    }

    public record UserSummaryDto(
        Long id,
        String fullName,
        String email,
        String bio,
        String avatarEmoji,
        Instant createdAt
    ) {
        public static UserSummaryDto from(User user) {
            return new UserSummaryDto(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getBio(),
                user.getAvatarEmoji(),
                user.getCreatedAt()
            );
        }
    }

    public record AuthResponse(
        String token,
        String tokenType,
        long expiresInMs,
        UserSummaryDto user
    ) {
        public static AuthResponse bearer(String token, long expiresInMs, User user) {
            return new AuthResponse(token, "Bearer", expiresInMs, UserSummaryDto.from(user));
        }
    }
}
