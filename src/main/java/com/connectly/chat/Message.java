package com.connectly.chat;

import com.connectly.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Base of the message hierarchy (JOINED inheritance): {@link RoomMessage} lives in a chat
 * room, {@link DirectMessage} in a private conversation. Deleting only sets a flag, so
 * reports that point to a message stay valid.
 */
@Entity
@Table(name = "messages")
@Inheritance(strategy = InheritanceType.JOINED)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @Column(nullable = false, length = 2000)
    private String content;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    private Instant editedAt;

    /** The message this one answers, in the same room or conversation; null for an ordinary message. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reply_to_id")
    private Message replyTo;

    @Column(nullable = false)
    private boolean deleted = false;

    protected Message(User sender, String content) {
        this.sender = sender;
        this.content = content;
    }
}
