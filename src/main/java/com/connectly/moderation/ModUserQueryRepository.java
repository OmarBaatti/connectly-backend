package com.connectly.moderation;

import com.connectly.common.PageResponse;
import com.connectly.user.Role;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * User search for moderators. Each row carries three computed values: whether the user is
 * banned, until when they are muted, and how many open reports concern their messages. They
 * are computed in an inner query so the outer one can filter and sort on them.
 */
@Repository
public class ModUserQueryRepository {

    private static final String INNER = """
            SELECT u.id, u.username, u.role, u.registered_at,
                   EXISTS (SELECT 1 FROM bans b WHERE b.user_id = u.id AND b.lifted_at IS NULL) AS banned,
                   (SELECT max(m.expires_at) FROM mutes m WHERE m.user_id = u.id AND m.expires_at > now()) AS muted_until,
                   (SELECT count(*) FROM message_reports r JOIN messages ms ON ms.id = r.message_id
                     WHERE ms.sender_id = u.id AND r.status = 'OPEN') AS open_reports
            FROM users u
            WHERE u.deleted_at IS NULL
            """;

    private final JdbcClient jdbc;

    public ModUserQueryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResponse<ModUserView> search(String text, Role role, Boolean banned, Boolean reported,
                                            UserSort sort, int page, int size) {
        StringBuilder inner = new StringBuilder(INNER);
        boolean hasText = text != null && !text.isBlank();
        if (hasText) {
            inner.append(" AND u.username ILIKE :text");
        }
        if (role != null) {
            inner.append(" AND u.role = :role");
        }
        StringBuilder outer = new StringBuilder(" WHERE 1 = 1");
        if (banned != null) {
            outer.append(banned ? " AND t.banned" : " AND NOT t.banned");
        }
        if (reported != null) {
            outer.append(reported ? " AND t.open_reports > 0" : " AND t.open_reports = 0");
        }
        String order = switch (sort) {
            case USERNAME -> " ORDER BY t.username, t.id";
            case REGISTERED -> " ORDER BY t.registered_at DESC, t.id DESC";
            case REPORTS -> " ORDER BY t.open_reports DESC, t.username, t.id";
        };

        var select = jdbc.sql("SELECT * FROM (" + inner + ") t" + outer + order + " LIMIT :limit OFFSET :offset");
        var count = jdbc.sql("SELECT count(*) FROM (" + inner + ") t" + outer);
        if (hasText) {
            String pattern = "%" + escapeLike(text.trim()) + "%";
            select = select.param("text", pattern);
            count = count.param("text", pattern);
        }
        if (role != null) {
            select = select.param("role", role.name());
            count = count.param("role", role.name());
        }

        List<ModUserView> content = select
                .param("limit", size)
                .param("offset", (long) page * size)
                .query((rs, row) -> map(rs))
                .list();
        return PageResponse.of(content, page, size, count.query(Long.class).single());
    }

    private ModUserView map(ResultSet rs) throws SQLException {
        OffsetDateTime registered = rs.getObject("registered_at", OffsetDateTime.class);
        OffsetDateTime mutedUntil = rs.getObject("muted_until", OffsetDateTime.class);
        return new ModUserView(
                rs.getLong("id"),
                rs.getString("username"),
                Role.valueOf(rs.getString("role")),
                registered.toInstant(),
                rs.getBoolean("banned"),
                mutedUntil == null ? null : mutedUntil.toInstant(),
                rs.getLong("open_reports"));
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
