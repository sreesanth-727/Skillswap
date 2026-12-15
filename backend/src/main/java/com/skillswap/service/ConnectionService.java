package com.skillswap.service;

import com.skillswap.dto.ConnectionDto.ConnectionItemDto;
import com.skillswap.dto.ConnectionDto.ConnectionsOverviewDto;
import com.skillswap.dto.ConnectionDto.CreateConnectionRequest;
import com.skillswap.dto.ConnectionDto.RespondConnectionRequest;
import com.skillswap.entity.Activity;
import com.skillswap.entity.Connection;
import com.skillswap.entity.ConnectionStatus;
import com.skillswap.entity.User;
import com.skillswap.exception.ApiException;
import com.skillswap.repository.ActivityRepository;
import com.skillswap.repository.ConnectionRepository;
import com.skillswap.repository.UserRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages skill-exchange connection requests, validation, ownership enforcement, and activity logging.
 */
@Service
public class ConnectionService {

    private final ConnectionRepository connectionRepository;
    private final UserRepository userRepository;
    private final ActivityRepository activityRepository;

    public ConnectionService(
        ConnectionRepository connectionRepository,
        UserRepository userRepository,
        ActivityRepository activityRepository
    ) {
        this.connectionRepository = connectionRepository;
        this.userRepository = userRepository;
        this.activityRepository = activityRepository;
    }

    @Transactional
    public ConnectionItemDto createConnection(Long currentUserId, CreateConnectionRequest request) {
        if (request.recipientId().equals(currentUserId)) {
            throw ApiException.badRequest("You cannot send a connection request to yourself");
        }

        User requester = userRepository.findById(currentUserId)
            .orElseThrow(() -> ApiException.unauthorized("Authentication required"));

        User recipient = userRepository.findById(request.recipientId())
            .orElseThrow(() -> ApiException.notFound("Recipient user not found"));

        List<Connection> existingConnections = connectionRepository.findAllBetweenUsers(
            currentUserId,
            recipient.getId()
        );

        Connection reusableRejected = null;
        for (Connection existing : existingConnections) {
            if (existing.getStatus() == ConnectionStatus.ACCEPTED) {
                throw ApiException.conflict("You are already connected with this user");
            }
            if (existing.getStatus() == ConnectionStatus.PENDING) {
                throw ApiException.conflict("A connection request is already pending with this user");
            }
            if (existing.getStatus() == ConnectionStatus.REJECTED
                && existing.getRequester().getId().equals(currentUserId)) {
                reusableRejected = existing;
            }
        }

        String cleanMessage = normalizeMessage(request.message());
        Connection toSave;
        if (reusableRejected != null) {
            reusableRejected.setStatus(ConnectionStatus.PENDING);
            reusableRejected.setMessage(cleanMessage);
            toSave = reusableRejected;
        } else {
            toSave = new Connection(requester, recipient, cleanMessage);
        }

        Connection saved = connectionRepository.save(toSave);

        activityRepository.save(new Activity(
            requester,
            "🤝",
            "Sent connection request",
            "Requested a skill swap with " + recipient.getFullName() + "."
        ));
        activityRepository.save(new Activity(
            recipient,
            "📩",
            "New connection request",
            requester.getFullName() + " wants to connect for a skill swap."
        ));

        return ConnectionItemDto.from(saved, currentUserId);
    }

    @Transactional(readOnly = true)
    public ConnectionsOverviewDto listConnections(Long currentUserId) {
        List<Connection> connections = connectionRepository.findAllForUser(currentUserId);
        List<ConnectionItemDto> incoming = new ArrayList<>();
        List<ConnectionItemDto> outgoing = new ArrayList<>();
        List<ConnectionItemDto> accepted = new ArrayList<>();

        for (Connection connection : connections) {
            ConnectionItemDto dto = ConnectionItemDto.from(connection, currentUserId);
            if (connection.getStatus() == ConnectionStatus.ACCEPTED) {
                accepted.add(dto);
            } else if (connection.getStatus() == ConnectionStatus.PENDING) {
                if (connection.getRecipient().getId().equals(currentUserId)) {
                    incoming.add(dto);
                } else {
                    outgoing.add(dto);
                }
            }
        }

        return new ConnectionsOverviewDto(incoming, outgoing, accepted);
    }

    @Transactional(readOnly = true)
    public ConnectionItemDto getConnection(Long currentUserId, Long connectionId) {
        Connection connection = findConnectionForParticipant(currentUserId, connectionId);
        return ConnectionItemDto.from(connection, currentUserId);
    }

    @Transactional
    public ConnectionItemDto respondToConnection(
        Long currentUserId,
        Long connectionId,
        RespondConnectionRequest request
    ) {
        if (request.status() == ConnectionStatus.PENDING) {
            throw ApiException.badRequest("Response status must be ACCEPTED or REJECTED");
        }

        Connection connection = findConnectionForParticipant(currentUserId, connectionId);

        if (!connection.getRecipient().getId().equals(currentUserId)) {
            throw ApiException.forbidden("Only the recipient can accept or reject this connection request");
        }

        if (connection.getStatus() != ConnectionStatus.PENDING) {
            throw ApiException.conflict("Connection request has already been processed");
        }

        connection.setStatus(request.status());
        Connection saved = connectionRepository.save(connection);

        User requester = saved.getRequester();
        User recipient = saved.getRecipient();
        if (request.status() == ConnectionStatus.ACCEPTED) {
            activityRepository.save(new Activity(
                requester,
                "🤝",
                "Connection accepted!",
                recipient.getFullName() + " accepted your skill swap request."
            ));
            activityRepository.save(new Activity(
                recipient,
                "🤝",
                "New skill swap connection!",
                "You connected with " + requester.getFullName() + "."
            ));
        } else {
            activityRepository.save(new Activity(
                recipient,
                "✉️",
                "Declined connection request",
                "You declined the request from " + requester.getFullName() + "."
            ));
        }

        return ConnectionItemDto.from(saved, currentUserId);
    }

    private Connection findConnectionForParticipant(Long currentUserId, Long connectionId) {
        Connection connection = connectionRepository.findWithUsersById(connectionId)
            .orElseThrow(() -> ApiException.notFound("Connection request not found"));

        boolean isRequester = connection.getRequester().getId().equals(currentUserId);
        boolean isRecipient = connection.getRecipient().getId().equals(currentUserId);
        if (!isRequester && !isRecipient) {
            throw ApiException.forbidden("You are not allowed to access this connection");
        }
        return connection;
    }

    private String normalizeMessage(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        return message.trim();
    }
}
