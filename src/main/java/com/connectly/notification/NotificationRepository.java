package com.connectly.notification;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The counts behind the notification badge, each a single query. */
@Repository
public class NotificationRepository {

    /** The unread rule is the one of the inbox: messages from the other person after this user last opened the chat. */
    private static final String UNREAD = """
            FROM direct_messages dm
            JOIN messages m ON m.id = dm.id
            JOIN conversations c ON c.id = dm.conversation_id
            WHERE (c.user_one_id = :me OR c.user_two_id = :me)
              AND NOT m.deleted AND m.sender_id <> :me
              AND (CASE WHEN c.user_one_id = :me THEN c.user_one_read_at ELSE c.user_two_read_at END IS NULL
                   OR m.created_at > CASE WHEN c.user_one_id = :me THEN c.user_one_read_at ELSE c.user_two_read_at END)
            """;

    private final JdbcClient jdbc;

    public NotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long unreadMessages(Long userId) {
        return jdbc.sql("SELECT count(*) " + UNREAD).param("me", userId).query(Long.class).single();
    }

    public long unreadConversations(Long userId) {
        return jdbc.sql("SELECT count(DISTINCT c.id) " + UNREAD).param("me", userId).query(Long.class).single();
    }

    public long incomingFriendRequests(Long userId) {
        return jdbc.sql("SELECT count(*) FROM friendships WHERE addressee_id = :me AND status = 'PENDING'")
                .param("me", userId)
                .query(Long.class)
                .single();
    }
}
