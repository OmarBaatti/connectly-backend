package com.connectly.moderation;

import com.connectly.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A temporary silence on a person: they cannot write anywhere until {@code expiresAt}. */
@Entity
@Table(name = "mutes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Mute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "muted_by_id", nullable = false)
    private User mutedBy;

    @Column(length = 500)
    private String reason;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant expiresAt;

    /** Ends the mute now; the row stays as history. */
    public void expireNow() {
        this.expiresAt = Instant.now();
    }

    public Mute(User user, User mutedBy, String reason, Instant expiresAt) {
        this.user = user;
        this.mutedBy = mutedBy;
        this.reason = reason;
        this.expiresAt = expiresAt;
    }
}
