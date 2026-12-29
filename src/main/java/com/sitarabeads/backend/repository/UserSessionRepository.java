package com.sitarabeads.backend.repository;

import com.sitarabeads.backend.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, Integer> {

    Optional<UserSession> findBySessionId(UUID sessionId);

    @Query("""
            SELECT s FROM UserSession s
            WHERE s.sessionId = :sessionId
              AND s.revokedAt IS NULL
              AND s.expiresAt > CURRENT_TIMESTAMP
            """)
    Optional<UserSession> findActiveBySessionId(@Param("sessionId") UUID sessionId);

    @Modifying
    @Query("UPDATE UserSession s SET s.revokedAt = CURRENT_TIMESTAMP WHERE s.sessionId = :sessionId AND s.revokedAt IS NULL")
    int revokeBySessionId(@Param("sessionId") UUID sessionId);

    @Modifying
    @Query("UPDATE UserSession s SET s.revokedAt = CURRENT_TIMESTAMP WHERE s.user.id = :userId AND s.revokedAt IS NULL")
    int revokeAllByUserId(@Param("userId") Integer userId);
}
