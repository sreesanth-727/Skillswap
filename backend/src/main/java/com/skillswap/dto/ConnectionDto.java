package com.skillswap.dto;

import com.skillswap.entity.Connection;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.User;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Request and response DTOs for skill-exchange connection requests.
 * Excludes passwordHash and email addresses from peer summaries.
 */
public final class ConnectionDto {

    private ConnectionDto() {
    }

    public record CreateConnectionRequest(
        @NotNull(message = "Recipient ID is required")
        Long recipientId,

        @Size(max = 500, message = "Message must not exceed 500 characters")
        String message
    ) {
    }

    public record RespondConnectionRequest(
        @NotNull(message = "Response status is required")
        ConnectionStatus status
    ) {
    }

    public record ConnectionPeerDto(
        Long userId,
        String fullName,
        String avatarEmoji,
        String bio
    ) {
        public static ConnectionPeerDto from(User user) {
            return new ConnectionPeerDto(
                user.getId(),
                user.getFullName(),
                user.getAvatarEmoji(),
                user.getBio()
            );
        }
    }

    public record ConnectionItemDto(
        Long id,
        ConnectionStatus status,
        String direction,
        String message,
        ConnectionPeerDto requester,
        ConnectionPeerDto recipient,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static ConnectionItemDto from(Connection connection, Long currentUserId) {
            String direction = connection.getRequester().getId().equals(currentUserId)
                ? "OUTGOING"
                : "INCOMING";
            return new ConnectionItemDto(
                connection.getId(),
                connection.getStatus(),
                direction,
                connection.getMessage(),
                ConnectionPeerDto.from(connection.getRequester()),
                ConnectionPeerDto.from(connection.getRecipient()),
                connection.getCreatedAt(),
                connection.getUpdatedAt()
            );
        }
    }

    public record ConnectionsOverviewDto(
        List<ConnectionItemDto> incoming,
        List<ConnectionItemDto> outgoing,
        List<ConnectionItemDto> accepted
    ) {
    }
}
