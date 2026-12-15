package com.skillswap.repository;

import com.skillswap.entity.Connection;
import com.skillswap.entity.ConnectionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConnectionRepository extends JpaRepository<Connection, Long> {

    @Query("""
        SELECT c FROM Connection c
        JOIN FETCH c.requester
        JOIN FETCH c.recipient
        WHERE c.requester.id = :userId OR c.recipient.id = :userId
        ORDER BY c.updatedAt DESC
        """)
    List<Connection> findAllForUser(@Param("userId") Long userId);

    @Query("""
        SELECT c FROM Connection c
        JOIN FETCH c.requester
        JOIN FETCH c.recipient
        WHERE (c.requester.id = :userA AND c.recipient.id = :userB)
           OR (c.requester.id = :userB AND c.recipient.id = :userA)
        ORDER BY c.updatedAt DESC
        """)
    List<Connection> findAllBetweenUsers(@Param("userA") Long userA, @Param("userB") Long userB);

    @Query("""
        SELECT c FROM Connection c
        JOIN FETCH c.requester
        JOIN FETCH c.recipient
        WHERE (c.requester.id = :userId AND c.recipient.id IN :targetIds)
           OR (c.recipient.id = :userId AND c.requester.id IN :targetIds)
        ORDER BY c.updatedAt DESC
        """)
    List<Connection> findBetweenUserAndTargets(
        @Param("userId") Long userId,
        @Param("targetIds") Collection<Long> targetIds
    );

    @Query("""
        SELECT COUNT(c) FROM Connection c
        WHERE (c.requester.id = :userId OR c.recipient.id = :userId)
          AND c.status = :status
        """)
    long countForUserByStatus(@Param("userId") Long userId, @Param("status") ConnectionStatus status);

    @EntityGraph(attributePaths = {"requester", "recipient"})
    Optional<Connection> findWithUsersById(Long id);
}
