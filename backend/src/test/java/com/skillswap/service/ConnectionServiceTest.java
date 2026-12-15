package com.skillswap.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class ConnectionServiceTest {

    private ConnectionRepository connectionRepository;
    private UserRepository userRepository;
    private ActivityRepository activityRepository;
    private ConnectionService connectionService;

    @BeforeEach
    void setUp() {
        connectionRepository = mock(ConnectionRepository.class);
        userRepository = mock(UserRepository.class);
        activityRepository = mock(ActivityRepository.class);
        connectionService = new ConnectionService(
            connectionRepository,
            userRepository,
            activityRepository
        );
    }

    @Test
    void createConnectionSucceedsAndRecordsActivitiesForBothUsers() {
        User requester = createUser(1L, "Arun");
        User recipient = createUser(2L, "Priya");

        when(userRepository.findById(1L)).thenReturn(Optional.of(requester));
        when(userRepository.findById(2L)).thenReturn(Optional.of(recipient));
        when(connectionRepository.findAllBetweenUsers(1L, 2L)).thenReturn(List.of());
        when(connectionRepository.save(any(Connection.class))).thenAnswer(inv -> {
            Connection c = inv.getArgument(0);
            ReflectionTestUtils.setField(c, "id", 10L);
            return c;
        });

        ConnectionItemDto dto = connectionService.createConnection(
            1L,
            new CreateConnectionRequest(2L, "  Would love to learn UI/UX! ")
        );

        assertEquals(10L, dto.id());
        assertEquals(ConnectionStatus.PENDING, dto.status());
        assertEquals("OUTGOING", dto.direction());
        assertEquals("Would love to learn UI/UX!", dto.message());
        verify(activityRepository, times(2)).save(any(Activity.class));
    }

    @Test
    void createConnectionRejectsSelfAndDuplicateRequests() {
        ApiException selfEx = assertThrows(
            ApiException.class,
            () -> connectionService.createConnection(1L, new CreateConnectionRequest(1L, null))
        );
        assertEquals(HttpStatus.BAD_REQUEST, selfEx.getStatus());

        User requester = createUser(1L, "Arun");
        User recipient = createUser(2L, "Priya");
        Connection existingPending = new Connection(recipient, requester, "Already sent");
        ReflectionTestUtils.setField(existingPending, "id", 99L);

        when(userRepository.findById(1L)).thenReturn(Optional.of(requester));
        when(userRepository.findById(2L)).thenReturn(Optional.of(recipient));
        when(connectionRepository.findAllBetweenUsers(1L, 2L)).thenReturn(List.of(existingPending));

        ApiException dupEx = assertThrows(
            ApiException.class,
            () -> connectionService.createConnection(1L, new CreateConnectionRequest(2L, "Hi"))
        );
        assertEquals(HttpStatus.CONFLICT, dupEx.getStatus());
        verify(connectionRepository, never()).save(any(Connection.class));
    }

    @Test
    void listConnectionsPartitionsIncomingOutgoingAndAccepted() {
        User me = createUser(1L, "Arun");
        User priya = createUser(2L, "Priya");
        User rahul = createUser(3L, "Rahul");
        User sneha = createUser(4L, "Sneha");

        Connection incoming = new Connection(priya, me, "Teach me Python");
        ReflectionTestUtils.setField(incoming, "id", 11L);
        Connection outgoing = new Connection(me, rahul, "Teach me Java");
        ReflectionTestUtils.setField(outgoing, "id", 12L);
        Connection accepted = new Connection(sneha, me, "Connected");
        ReflectionTestUtils.setField(accepted, "id", 13L);
        accepted.setStatus(ConnectionStatus.ACCEPTED);

        when(connectionRepository.findAllForUser(1L)).thenReturn(List.of(incoming, outgoing, accepted));

        ConnectionsOverviewDto overview = connectionService.listConnections(1L);

        assertEquals(1, overview.incoming().size());
        assertEquals(11L, overview.incoming().get(0).id());
        assertEquals(1, overview.outgoing().size());
        assertEquals(12L, overview.outgoing().get(0).id());
        assertEquals(1, overview.accepted().size());
        assertEquals(13L, overview.accepted().get(0).id());
    }

    @Test
    void getConnectionEnforcesParticipantAccess() {
        User arun = createUser(1L, "Arun");
        User priya = createUser(2L, "Priya");
        Connection conn = new Connection(arun, priya, "Hi");
        ReflectionTestUtils.setField(conn, "id", 20L);

        when(connectionRepository.findWithUsersById(20L)).thenReturn(Optional.of(conn));

        assertEquals(20L, connectionService.getConnection(1L, 20L).id());
        assertEquals(20L, connectionService.getConnection(2L, 20L).id());

        ApiException forbidden = assertThrows(
            ApiException.class,
            () -> connectionService.getConnection(99L, 20L)
        );
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatus());
    }

    @Test
    void respondToConnectionAcceptsValidAndEnforcesRecipientAndStateRules() {
        User requester = createUser(1L, "Arun");
        User recipient = createUser(2L, "Priya");
        Connection conn = new Connection(requester, recipient, "Swap?");
        ReflectionTestUtils.setField(conn, "id", 30L);

        when(connectionRepository.findWithUsersById(30L)).thenReturn(Optional.of(conn));
        when(connectionRepository.save(any(Connection.class))).thenAnswer(inv -> inv.getArgument(0));

        ApiException invalidStatus = assertThrows(
            ApiException.class,
            () -> connectionService.respondToConnection(2L, 30L, new RespondConnectionRequest(ConnectionStatus.PENDING))
        );
        assertEquals(HttpStatus.BAD_REQUEST, invalidStatus.getStatus());

        ApiException requesterCannotAccept = assertThrows(
            ApiException.class,
            () -> connectionService.respondToConnection(1L, 30L, new RespondConnectionRequest(ConnectionStatus.ACCEPTED))
        );
        assertEquals(HttpStatus.FORBIDDEN, requesterCannotAccept.getStatus());

        ConnectionItemDto accepted = connectionService.respondToConnection(
            2L, 30L, new RespondConnectionRequest(ConnectionStatus.ACCEPTED)
        );
        assertEquals(ConnectionStatus.ACCEPTED, accepted.status());
        verify(activityRepository, times(2)).save(any(Activity.class));

        ApiException alreadyProcessed = assertThrows(
            ApiException.class,
            () -> connectionService.respondToConnection(2L, 30L, new RespondConnectionRequest(ConnectionStatus.REJECTED))
        );
        assertEquals(HttpStatus.CONFLICT, alreadyProcessed.getStatus());
    }

    private User createUser(Long id, String name) {
        User user = new User(name, name.toLowerCase() + "@example.com", "hashed");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
