package com.connectly.chat;

import com.connectly.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A private chat between two users. The service layer always stores the user with the lower
 * id as {@code userOne}, so a pair has exactly one conversation.
 */
@Entity
@Table(name = "conversations", uniqueConstraints = @UniqueConstraint(columnNames = {"user_one_id", "user_two_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_one_id", nullable = false)
    private User userOne;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_two_id", nullable = false)
    private User userTwo;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** When each participant last opened the conversation; messages after it are unread. Null: never opened. */
    private Instant userOneReadAt;
    private Instant userTwoReadAt;

    public Conversation(User userOne, User userTwo) {
        this.userOne = userOne;
        this.userTwo = userTwo;
    }

    /** Records that {@code userId} has now seen everything in the conversation. */
    public void markRead(Long userId, Instant at) {
        if (userOne.getId().equals(userId)) {
            userOneReadAt = at;
        } else {
            userTwoReadAt = at;
        }
    }
}
