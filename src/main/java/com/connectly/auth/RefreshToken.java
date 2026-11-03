package com.connectly.auth;

import com.connectly.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * One link in a login session's chain of refresh tokens. Only a hash of the token is stored, so a
 * copy of the table cannot be used to log in. Every use replaces the token with a new one in the
 * same {@code familyId}; a token that is used again after that signals theft and ends the family.
 */
@Entity
@Table(name = "refresh_tokens", indexes = @Index(name = "idx_refresh_tokens_user", columnList = "user_id"))
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** SHA-256 of the token, in hex. */
    @Column(nullable = false, unique = true, length = 64, updatable = false)
    private String tokenHash;

    /** Shared by all tokens that came from one login. */
    @Column(nullable = false, updatable = false, length = 36)
    private String familyId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false, updatable = false)
    private Instant expiresAt;

    /** Set when the token was used up, or when its session ended (logout, theft, password change). */
    private Instant revokedAt;

    public RefreshToken(User user, String tokenHash, String familyId, Instant expiresAt) {
        this.user = user;
        this.tokenHash = tokenHash;
        this.familyId = familyId;
        this.expiresAt = expiresAt;
    }
}
