package com.sitarabeads.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Refresh-token session for a user.
 * {@code sessionId} is a public opaque UUID; {@code refreshHash} stores a one-way hash of the refresh token.
 */
@Entity
@Table(
        name = "user_sessions",
        indexes = {
                @Index(name = "idx_user_sessions_session_id", columnList = "session_id", unique = true),
                @Index(name = "idx_user_sessions_user_id", columnList = "user_id"),
                @Index(name = "idx_user_sessions_expires_at", columnList = "expires_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserSession extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Public opaque session identifier (returned to the client). */
    @Column(name = "session_id", nullable = false, unique = true, length = 36, updatable = false)
    @Builder.Default
    private UUID sessionId = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** One-way hash of the refresh token — never store the raw token. */
    @Column(name = "refresh_hash", nullable = false, length = 255)
    private String refreshHash;

    @Column(name = "user_agent", length = 512)
    private String userAgent;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Non-null when the session has been explicitly revoked. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    public boolean isActive() {
        return revokedAt == null && expiresAt != null && Instant.now().isBefore(expiresAt);
    }

    public void revoke() {
        this.revokedAt = Instant.now();
    }
}
