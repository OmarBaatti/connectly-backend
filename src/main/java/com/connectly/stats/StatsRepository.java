package com.connectly.stats;

import com.connectly.chat.RoomType;
import com.connectly.stats.StatsResponses.*;
import com.connectly.user.LocationMode;
import com.connectly.user.Role;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * All statistics are read-only aggregate queries (GROUP BY, COUNT DISTINCT, subqueries and
 * generate_series for gap-free time series). Dates are always UTC. Deleted messages never count.
 */
@Repository
public class StatsRepository {

    private static final String ROOM_TYPE_JOINS = """
            LEFT JOIN global_chat_rooms g ON g.id = r.id
            LEFT JOIN country_chat_rooms cr ON cr.id = r.id
            LEFT JOIN region_chat_rooms rr ON rr.id = r.id
            LEFT JOIN interest_chat_rooms ir ON ir.id = r.id
            """;

    private final JdbcClient jdbc;

    public StatsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // --- rooms -----------------------------------------------------------------------------

    public List<RoomActivity> topRooms(OffsetDateTime since, RoomType type, int limit) {
        String typeFilter = type == null ? "" : switch (type) {
            case GLOBAL -> " AND g.id IS NOT NULL";
            case COUNTRY -> " AND cr.id IS NOT NULL";
            case REGION -> " AND rr.id IS NOT NULL";
            case INTEREST -> " AND ir.id IS NOT NULL";
        };
        return jdbc.sql("""
                        SELECT r.id, r.name,
                               CASE WHEN g.id IS NOT NULL THEN 'GLOBAL'
                                    WHEN cr.id IS NOT NULL THEN 'COUNTRY'
                                    WHEN rr.id IS NOT NULL THEN 'REGION'
                                    ELSE 'INTEREST' END AS type,
                               count(*) AS messages,
                               count(DISTINCT m.sender_id) AS authors,
                               max(m.created_at) AS last_message_at
                        FROM room_messages rm
                        JOIN messages m ON m.id = rm.id
                        JOIN chat_rooms r ON r.id = rm.room_id
                        """ + ROOM_TYPE_JOINS + """
                        WHERE NOT m.deleted AND m.created_at >= :since
                        """ + typeFilter + " " + """
                        GROUP BY r.id, r.name, g.id, cr.id, rr.id
                        ORDER BY messages DESC, authors DESC, r.name, r.id
                        LIMIT :limit
                        """)
                .param("since", since)
                .param("limit", limit)
                .query((rs, row) -> new RoomActivity(
                        rs.getLong("id"), rs.getString("name"), RoomType.valueOf(rs.getString("type")),
                        rs.getLong("messages"), rs.getLong("authors"),
                        rs.getObject("last_message_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    public boolean roomExists(Long roomId) {
        return jdbc.sql("SELECT count(*) FROM chat_rooms WHERE id = :id").param("id", roomId)
                .query(Long.class).single() > 0;
    }

    /** One point per day from {@code from} to {@code to} inclusive, zeros included. */
    public List<DailyPoint> roomDaily(Long roomId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT CAST(d AS date) AS day, COALESCE(s.messages, 0) AS messages, COALESCE(s.authors, 0) AS authors
                        FROM generate_series(CAST(:from AS date), CAST(:to AS date), INTERVAL '1 day') d
                        LEFT JOIN (
                            SELECT CAST(m.created_at AT TIME ZONE 'UTC' AS date) AS day,
                                   count(*) AS messages, count(DISTINCT m.sender_id) AS authors
                            FROM room_messages rm
                            JOIN messages m ON m.id = rm.id
                            WHERE rm.room_id = :roomId AND NOT m.deleted AND m.created_at >= :fromTs
                            GROUP BY 1
                        ) s ON s.day = CAST(d AS date)
                        ORDER BY day
                        """)
                .param("from", from)
                .param("to", to)
                .param("roomId", roomId)
                .param("fromTs", startOf(from))
                .query((rs, row) -> new DailyPoint(
                        rs.getObject("day", LocalDate.class), rs.getLong("messages"), rs.getLong("authors")))
                .list();
    }

    // --- people ----------------------------------------------------------------------------

    public List<UserActivity> topUsers(OffsetDateTime since, int limit) {
        return jdbc.sql("""
                        SELECT u.id, u.username, u.profile_image_url,
                               count(*) AS messages, count(DISTINCT rm.room_id) AS rooms
                        FROM room_messages rm
                        JOIN messages m ON m.id = rm.id
                        JOIN users u ON u.id = m.sender_id
                        WHERE NOT m.deleted AND m.created_at >= :since
                          AND NOT EXISTS (SELECT 1 FROM bans b WHERE b.user_id = u.id AND b.lifted_at IS NULL)
                        GROUP BY u.id, u.username, u.profile_image_url
                        ORDER BY messages DESC, rooms DESC, u.username
                        LIMIT :limit
                        """)
                .param("since", since)
                .param("limit", limit)
                .query((rs, row) -> new UserActivity(
                        rs.getLong("id"), rs.getString("username"), rs.getString("profile_image_url"),
                        rs.getLong("messages"), rs.getLong("rooms")))
                .list();
    }

    public List<CountryStat> countries(int limit) {
        return jdbc.sql("""
                        SELECT c.code, c.name, c.flag_url,
                               COALESCE(u.users, 0) AS users, COALESCE(m.messages, 0) AS messages
                        FROM countries c
                        LEFT JOIN (
                            SELECT country_id, count(*) AS users
                            FROM user_locations
                            WHERE mode <> 'ANONYMOUS' AND country_id IS NOT NULL
                            GROUP BY country_id
                        ) u ON u.country_id = c.id
                        LEFT JOIN (
                            SELECT cr.country_id, count(*) AS messages
                            FROM room_messages rm
                            JOIN messages ms ON ms.id = rm.id
                            JOIN country_chat_rooms cr ON cr.id = rm.room_id
                            WHERE NOT ms.deleted
                            GROUP BY cr.country_id
                        ) m ON m.country_id = c.id
                        WHERE COALESCE(u.users, 0) > 0 OR COALESCE(m.messages, 0) > 0
                        ORDER BY users DESC, messages DESC, c.name
                        LIMIT :limit
                        """)
                .param("limit", limit)
                .query((rs, row) -> new CountryStat(
                        rs.getString("code"), rs.getString("name"), rs.getString("flag_url"),
                        rs.getLong("users"), rs.getLong("messages")))
                .list();
    }

    public MyStats myStats(Long userId) {
        var counts = jdbc.sql("""
                        SELECT
                          (SELECT count(*) FROM room_messages rm JOIN messages m ON m.id = rm.id
                            WHERE m.sender_id = :me AND NOT m.deleted) AS room_messages,
                          (SELECT count(*) FROM direct_messages dm JOIN messages m ON m.id = dm.id
                            WHERE m.sender_id = :me AND NOT m.deleted) AS direct_messages,
                          (SELECT count(*) FROM reactions WHERE user_id = :me) AS reactions_given,
                          (SELECT count(*) FROM reactions r JOIN messages m ON m.id = r.message_id
                            WHERE m.sender_id = :me AND NOT m.deleted) AS reactions_received,
                          (SELECT count(*) FROM friendships
                            WHERE status = 'ACCEPTED' AND (requester_id = :me OR addressee_id = :me)) AS friends,
                          (SELECT min(created_at) FROM messages WHERE sender_id = :me AND NOT deleted) AS first_message_at
                        """)
                .param("me", userId)
                .query((rs, row) -> new MyCounts(
                        rs.getLong("room_messages"), rs.getLong("direct_messages"), rs.getLong("reactions_given"),
                        rs.getLong("reactions_received"), rs.getLong("friends"),
                        rs.getObject("first_message_at", OffsetDateTime.class)))
                .single();

        List<FavoriteRoom> favorites = jdbc.sql("""
                        SELECT r.id, r.name, count(*) AS messages
                        FROM room_messages rm
                        JOIN messages m ON m.id = rm.id
                        JOIN chat_rooms r ON r.id = rm.room_id
                        WHERE m.sender_id = :me AND NOT m.deleted
                        GROUP BY r.id, r.name
                        ORDER BY messages DESC, r.name
                        LIMIT 3
                        """)
                .param("me", userId)
                .query((rs, row) -> new FavoriteRoom(rs.getLong("id"), rs.getString("name"), rs.getLong("messages")))
                .list();

        List<EmojiCount> emoji = jdbc.sql("""
                        SELECT r.emoji, count(*) AS total
                        FROM reactions r
                        JOIN messages m ON m.id = r.message_id
                        WHERE m.sender_id = :me AND NOT m.deleted
                        GROUP BY r.emoji
                        ORDER BY total DESC, r.emoji
                        LIMIT 3
                        """)
                .param("me", userId)
                .query((rs, row) -> new EmojiCount(rs.getString("emoji"), rs.getLong("total")))
                .list();

        return new MyStats(counts.roomMessages(), counts.directMessages(), counts.reactionsGiven(),
                counts.reactionsReceived(), counts.friends(),
                counts.firstMessageAt() == null ? null : counts.firstMessageAt().toInstant(), favorites, emoji);
    }

    private record MyCounts(long roomMessages, long directMessages, long reactionsGiven, long reactionsReceived,
                            long friends, OffsetDateTime firstMessageAt) {
    }

    // --- moderation ------------------------------------------------------------------------

    public ModerationOverview moderationOverview(OffsetDateTime weekAgo, OffsetDateTime monthAgo) {
        List<ReportedUser> reported = jdbc.sql("""
                        SELECT u.id, u.username, count(*) AS open_reports
                        FROM message_reports r
                        JOIN messages m ON m.id = r.message_id
                        JOIN users u ON u.id = m.sender_id
                        WHERE r.status = 'OPEN'
                        GROUP BY u.id, u.username
                        ORDER BY open_reports DESC, u.username
                        LIMIT 5
                        """)
                .query((rs, row) -> new ReportedUser(rs.getLong("id"), rs.getString("username"), rs.getLong("open_reports")))
                .list();

        List<ModeratorWorkload> workload = jdbc.sql("""
                        SELECT u.id, u.username, count(*) AS closed
                        FROM message_reports r
                        JOIN users u ON u.id = r.handled_by_id
                        WHERE r.status <> 'OPEN' AND r.handled_at >= :monthAgo
                        GROUP BY u.id, u.username
                        ORDER BY closed DESC, u.username
                        """)
                .param("monthAgo", monthAgo)
                .query((rs, row) -> new ModeratorWorkload(rs.getLong("id"), rs.getString("username"), rs.getLong("closed")))
                .list();

        return jdbc.sql("""
                        SELECT
                          (SELECT count(*) FROM message_reports WHERE status = 'OPEN') AS open_reports,
                          (SELECT min(created_at) FROM message_reports WHERE status = 'OPEN') AS oldest_open,
                          (SELECT count(*) FROM message_reports WHERE created_at >= :weekAgo) AS opened_week,
                          (SELECT count(*) FROM message_reports WHERE status <> 'OPEN' AND handled_at >= :weekAgo) AS closed_week,
                          (SELECT avg(EXTRACT(EPOCH FROM (handled_at - created_at)) / 3600.0)
                             FROM message_reports WHERE status <> 'OPEN' AND handled_at >= :monthAgo) AS avg_hours,
                          (SELECT count(*) FROM mutes WHERE expires_at > now()) AS active_mutes,
                          (SELECT count(*) FROM bans WHERE lifted_at IS NULL) AS active_bans,
                          (SELECT count(*) FROM mutes WHERE created_at >= :weekAgo) AS mutes_week,
                          (SELECT count(*) FROM bans WHERE created_at >= :weekAgo) AS bans_week
                        """)
                .param("weekAgo", weekAgo)
                .param("monthAgo", monthAgo)
                .query((rs, row) -> {
                    OffsetDateTime oldest = rs.getObject("oldest_open", OffsetDateTime.class);
                    java.math.BigDecimal avg = rs.getBigDecimal("avg_hours");
                    return new ModerationOverview(
                            rs.getLong("open_reports"), oldest == null ? null : oldest.toInstant(),
                            rs.getLong("opened_week"), rs.getLong("closed_week"),
                            avg == null ? null : Math.round(avg.doubleValue() * 10) / 10.0,
                            rs.getLong("active_mutes"), rs.getLong("active_bans"),
                            rs.getLong("mutes_week"), rs.getLong("bans_week"),
                            reported, workload);
                })
                .single();
    }

    // --- platform --------------------------------------------------------------------------

    public AdminOverview adminOverview(OffsetDateTime dayAgo, OffsetDateTime weekAgo, OffsetDateTime monthAgo,
                                       LocalDate seriesFrom, LocalDate seriesTo) {
        Map<Role, Long> byRole = new EnumMap<>(Role.class);
        for (Role role : Role.values()) {
            byRole.put(role, 0L);
        }
        jdbc.sql("SELECT role, count(*) AS total FROM users WHERE deleted_at IS NULL GROUP BY role")
                .query((rs, row) -> {
                    byRole.put(Role.valueOf(rs.getString("role")), rs.getLong("total"));
                    return null;
                }).list();

        Map<LocationMode, Long> byMode = new EnumMap<>(LocationMode.class);
        for (LocationMode mode : LocationMode.values()) {
            byMode.put(mode, 0L);
        }
        jdbc.sql("SELECT mode, count(*) AS total FROM user_locations GROUP BY mode")
                .query((rs, row) -> {
                    byMode.put(LocationMode.valueOf(rs.getString("mode")), rs.getLong("total"));
                    return null;
                }).list();

        List<DailyCount> newUsers = dailyCounts("users", "registered_at", "", seriesFrom, seriesTo);
        List<DailyCount> messages = dailyCounts("messages", "created_at", "AND NOT deleted", seriesFrom, seriesTo);

        return jdbc.sql("""
                        SELECT
                          (SELECT count(*) FROM users WHERE deleted_at IS NULL) AS total_users,
                          (SELECT count(*) FROM users WHERE deleted_at IS NULL AND registered_at >= :weekAgo) AS users_week,
                          (SELECT count(*) FROM users WHERE deleted_at IS NULL AND registered_at >= :monthAgo) AS users_month,
                          (SELECT count(DISTINCT user_id) FROM bans WHERE lifted_at IS NULL) AS banned,
                          (SELECT count(*) FROM room_messages rm JOIN messages m ON m.id = rm.id WHERE NOT m.deleted) AS room_messages,
                          (SELECT count(*) FROM direct_messages dm JOIN messages m ON m.id = dm.id WHERE NOT m.deleted) AS direct_messages,
                          (SELECT count(*) FROM messages WHERE NOT deleted AND created_at >= :dayAgo) AS messages_day,
                          (SELECT count(*) FROM messages WHERE NOT deleted AND created_at >= :weekAgo) AS messages_week,
                          (SELECT count(*) FROM reactions) AS reactions,
                          (SELECT count(*) FROM friendships WHERE status = 'ACCEPTED') AS friendships,
                          (SELECT count(*) FROM conversations) AS conversations,
                          (SELECT count(*) FROM chat_rooms) AS rooms,
                          (SELECT count(DISTINCT rm.room_id) FROM room_messages rm JOIN messages m ON m.id = rm.id WHERE NOT m.deleted) AS rooms_with_messages
                        """)
                .param("dayAgo", dayAgo)
                .param("weekAgo", weekAgo)
                .param("monthAgo", monthAgo)
                .query((rs, row) -> new AdminOverview(
                        rs.getLong("total_users"), rs.getLong("users_week"), rs.getLong("users_month"),
                        byRole, byMode, rs.getLong("banned"),
                        rs.getLong("room_messages"), rs.getLong("direct_messages"),
                        rs.getLong("messages_day"), rs.getLong("messages_week"),
                        rs.getLong("reactions"), rs.getLong("friendships"), rs.getLong("conversations"),
                        rs.getLong("rooms"), rs.getLong("rooms_with_messages"),
                        newUsers, messages))
                .single();
    }

    /** Rows per UTC day for one table; table and column names are fixed strings from this class. */
    private List<DailyCount> dailyCounts(String table, String column, String extraCondition,
                                         LocalDate from, LocalDate to) {
        return jdbc.sql("SELECT CAST(d AS date) AS day, COALESCE(s.total, 0) AS total "
                        + "FROM generate_series(CAST(:from AS date), CAST(:to AS date), INTERVAL '1 day') d "
                        + "LEFT JOIN (SELECT CAST(" + column + " AT TIME ZONE 'UTC' AS date) AS day, count(*) AS total "
                        + "FROM " + table + " WHERE " + column + " >= :fromTs " + extraCondition + " GROUP BY 1) s "
                        + "ON s.day = CAST(d AS date) ORDER BY day")
                .param("from", from)
                .param("to", to)
                .param("fromTs", startOf(from))
                .query((rs, row) -> new DailyCount(rs.getObject("day", LocalDate.class), rs.getLong("total")))
                .list();
    }

    private static OffsetDateTime startOf(LocalDate day) {
        return day.atStartOfDay().atOffset(ZoneOffset.UTC);
    }
}
