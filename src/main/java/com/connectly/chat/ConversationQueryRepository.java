package com.connectly.chat;

import com.connectly.common.PageResponse;
import com.connectly.user.UserSummary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * The inbox: a user's conversations, most recently active first, each with the other person and
 * the last message. The last message comes from a LATERAL subquery, which runs once per
 * conversation and stops at the first row, so it stays cheap however long the chats are.
 */
@Repository
public class ConversationQueryRepository {

    private static final String SELECT = """
            SELECT c.id, c.created_at, o.id AS other_id, o.username AS other_username,
                   o.profile_image_url AS other_image,
                   lm.content AS last_content, lm.created_at AS last_at, lm.sender_id AS last_sender,
                   (SELECT count(*)
                    FROM direct_messages dm2
                    JOIN messages m2 ON m2.id = dm2.id
                    WHERE dm2.conversation_id = c.id AND NOT m2.deleted AND m2.sender_id <> :me
                      AND (CASE WHEN c.user_one_id = :me THEN c.user_one_read_at ELSE c.user_two_read_at END IS NULL
                           OR m2.created_at > CASE WHEN c.user_one_id = :me THEN c.user_one_read_at ELSE c.user_two_read_at END)
                   ) AS unread
            FROM conversations c
            JOIN users o ON o.id = CASE WHEN c.user_one_id = :me THEN c.user_two_id ELSE c.user_one_id END
            LEFT JOIN LATERAL (
                SELECT m.content, m.created_at, m.sender_id
                FROM direct_messages dm
                JOIN messages m ON m.id = dm.id
                WHERE dm.conversation_id = c.id AND NOT m.deleted
                ORDER BY m.id DESC
                LIMIT 1
            ) lm ON true
            WHERE (c.user_one_id = :me OR c.user_two_id = :me)
            """;

    private final JdbcClient jdbc;

    public ConversationQueryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResponse<ConversationResponse> findForUser(Long userId, int page, int size) {
        List<ConversationResponse> content = jdbc.sql(SELECT
                        + " ORDER BY COALESCE(lm.created_at, c.created_at) DESC, c.id DESC LIMIT :limit OFFSET :offset")
                .param("me", userId)
                .param("limit", size)
                .param("offset", (long) page * size)
                .query((rs, row) -> map(rs, userId))
                .list();
        long total = jdbc.sql("SELECT count(*) FROM conversations c WHERE c.user_one_id = :me OR c.user_two_id = :me")
                .param("me", userId)
                .query(Long.class)
                .single();
        return PageResponse.of(content, page, size, total);
    }

    public Optional<ConversationResponse> findOne(Long userId, Long conversationId) {
        return jdbc.sql(SELECT + " AND c.id = :id")
                .param("me", userId)
                .param("id", conversationId)
                .query((rs, row) -> map(rs, userId))
                .optional();
    }

    private ConversationResponse map(ResultSet rs, Long userId) throws SQLException {
        OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
        OffsetDateTime lastAt = rs.getObject("last_at", OffsetDateTime.class);
        ConversationResponse.LastMessage last = lastAt == null ? null : new ConversationResponse.LastMessage(
                rs.getString("last_content"), lastAt.toInstant(), rs.getLong("last_sender") == userId);
        return new ConversationResponse(
                rs.getLong("id"),
                new UserSummary(rs.getLong("other_id"), rs.getString("other_username"), rs.getString("other_image")),
                last,
                (lastAt == null ? created : lastAt).toInstant(),
                rs.getLong("unread"));
    }
}
