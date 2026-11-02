package com.connectly.chat;

import com.connectly.common.PageResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Room listing as native SQL. Rooms are spread over a base table and one table per kind
 * (joined inheritance), so one query joins them all to report each room's type, country,
 * region or category, and its activity (message count and last message, deleted ones ignored).
 * Filters are optional and always bound as parameters; only fixed SQL fragments are appended.
 */
@Repository
public class RoomQueryRepository {

    private static final String JOINS = """
            FROM chat_rooms r
            LEFT JOIN global_chat_rooms g ON g.id = r.id
            LEFT JOIN country_chat_rooms cr ON cr.id = r.id
            LEFT JOIN region_chat_rooms rr ON rr.id = r.id
            LEFT JOIN interest_chat_rooms ir ON ir.id = r.id
            LEFT JOIN regions rg ON rg.id = rr.region_id
            LEFT JOIN categories cat ON cat.id = ir.category_id
            LEFT JOIN countries co ON co.id = COALESCE(cr.country_id, rg.country_id, ir.country_id)
            """;

    private static final String STATS_JOIN = """
            LEFT JOIN (
                SELECT rm.room_id, count(*) AS message_count, max(m.created_at) AS last_message_at
                FROM room_messages rm
                JOIN messages m ON m.id = rm.id
                WHERE NOT m.deleted
                GROUP BY rm.room_id
            ) stats ON stats.room_id = r.id
            """;

    private static final String SELECT = """
            SELECT r.id, r.name,
                   CASE WHEN g.id IS NOT NULL THEN 'GLOBAL'
                        WHEN cr.id IS NOT NULL THEN 'COUNTRY'
                        WHEN rr.id IS NOT NULL THEN 'REGION'
                        ELSE 'INTEREST' END AS type,
                   co.code AS country_code, co.name AS country_name, co.flag_url,
                   rg.name AS region_name, cat.name AS category_name,
                   COALESCE(stats.message_count, 0) AS message_count, stats.last_message_at
            """;

    private final JdbcClient jdbc;

    public RoomQueryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResponse<RoomResponse> search(RoomType type, String text, String countryCode,
                                             RoomSort sort, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        if (type != null) {
            where.append(switch (type) {
                case GLOBAL -> " AND g.id IS NOT NULL";
                case COUNTRY -> " AND cr.id IS NOT NULL";
                case REGION -> " AND rr.id IS NOT NULL";
                case INTEREST -> " AND ir.id IS NOT NULL";
            });
        }
        if (text != null && !text.isBlank()) {
            where.append(" AND r.name ILIKE :text");
        }
        if (countryCode != null && !countryCode.isBlank()) {
            where.append(" AND co.code = :countryCode");
        }
        String order = sort == RoomSort.ACTIVITY
                ? " ORDER BY stats.last_message_at DESC NULLS LAST, r.name, r.id"
                : " ORDER BY r.name, r.id";

        var select = jdbc.sql(SELECT + JOINS + STATS_JOIN + where + order + " LIMIT :limit OFFSET :offset");
        var count = jdbc.sql("SELECT count(*) " + JOINS + where);
        if (text != null && !text.isBlank()) {
            String pattern = "%" + escapeLike(text.trim()) + "%";
            select = select.param("text", pattern);
            count = count.param("text", pattern);
        }
        if (countryCode != null && !countryCode.isBlank()) {
            select = select.param("countryCode", countryCode.toUpperCase());
            count = count.param("countryCode", countryCode.toUpperCase());
        }

        List<RoomResponse> content = select
                .param("limit", size)
                .param("offset", (long) page * size)
                .query((rs, row) -> map(rs))
                .list();
        long total = count.query(Long.class).single();
        return PageResponse.of(content, page, size, total);
    }

    public Optional<RoomResponse> findById(Long id) {
        return jdbc.sql(SELECT + JOINS + STATS_JOIN + " WHERE r.id = :id")
                .param("id", id)
                .query((rs, row) -> map(rs))
                .optional();
    }

    private RoomResponse map(java.sql.ResultSet rs) throws java.sql.SQLException {
        OffsetDateTime last = rs.getObject("last_message_at", OffsetDateTime.class);
        return new RoomResponse(
                rs.getLong("id"),
                rs.getString("name"),
                RoomType.valueOf(rs.getString("type")),
                rs.getString("country_code"),
                rs.getString("country_name"),
                rs.getString("flag_url"),
                rs.getString("region_name"),
                rs.getString("category_name"),
                rs.getLong("message_count"),
                last == null ? null : last.toInstant());
    }

    /** Makes %, _ and \ match literally inside a LIKE pattern. */
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
