package com.sitarabeads.backend.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Machine / service clients authenticated via HTTP Basic.
 * {@code clientSecret} stores a BCrypt hash — never the plain value.
 * One client may have multiple rows (same clientId/secret, different {@code pattern}).
 * {@code pattern} is an Ant-style path pattern (e.g. {@code /api/v1/auth/refresh}).
 */
@Entity
@Table(
        name = "basic_auth_clients",
        indexes = {
                @Index(name = "idx_basic_auth_clients_client_id", columnList = "client_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BasicAuthClient extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "client_id", nullable = false, length = 100)
    private String clientId;

    /** BCrypt hash of the secret — never store the plain value. */
    @Column(name = "client_secret", nullable = false, length = 255)
    private String clientSecret;

    /**
     * Ant-style path pattern this client is allowed to call
     * (e.g. {@code /api/v1/auth/refresh} or {@code /api/v1/auth/**}).
     */
    @Column(name = "pattern", nullable = false, length = 255)
    private String pattern;
}
