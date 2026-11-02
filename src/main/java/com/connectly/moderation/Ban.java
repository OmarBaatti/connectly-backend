package com.connectly.moderation;

import com.connectly.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A ban stays active until {@code liftedAt} is set, so the history is kept. */
@Entity
@Table(name = "bans")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ban {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "banned_by_id", nullable = false)
    private User bannedBy;

    @Column(length = 500)
    private String reason;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant liftedAt;

    public Ban(User user, User bannedBy, String reason) {
        this.user = user;
        this.bannedBy = bannedBy;
        this.reason = reason;
    }
}
