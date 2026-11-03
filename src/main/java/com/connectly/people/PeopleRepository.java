package com.connectly.people;

import com.connectly.common.PageResponse;
import com.connectly.social.Relationship;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The people list as native SQL. One inner query builds a row per listed user with everything a stranger may see;
 * the outer query applies the scope (nearby, zone, friends, online), orders and pages. Privacy is decided in the
 * inner query: the place only for modes that share it, the point and distance only for shifted pins, and only
 * users who chose to be listed and are not banned appear at all. The real position is used only to measure the
 * distance from the caller and is never selected.
 */
@Repository
public class PeopleRepository {

    /** A name search value never reaches the SQL text, only a bound parameter. {@code %s} is the optional name filter. */
    private static final String INNER = """
            SELECT u.id, u.username, u.first_name, u.profile_image_url, u.show_online,
                   CASE WHEN l.mode IN ('SHIFTED', 'REGION_ONLY') THEN c.code END AS country_code,
                   CASE WHEN l.mode IN ('SHIFTED', 'REGION_ONLY') THEN c.name END AS country_name,
                   CASE WHEN l.mode IN ('SHIFTED', 'REGION_ONLY') THEN r.name END AS region_name,
                   CASE WHEN l.mode IN ('SHIFTED', 'REGION_ONLY') THEN r.code END AS region_code,
                   CASE WHEN l.mode = 'SHIFTED' THEN l.public_latitude END AS lat,
                   CASE WHEN l.mode = 'SHIFTED' THEN l.public_longitude END AS lng,
                   CASE WHEN l.mode = 'SHIFTED' AND l.public_latitude IS NOT NULL AND :hasCenter THEN
                       2 * 6371.0088 * asin(sqrt(least(1.0,
                           power(sin(radians(l.public_latitude - :centerLat) / 2), 2)
                           + cos(radians(:centerLat)) * cos(radians(l.public_latitude))
                             * power(sin(radians(l.public_longitude - :centerLng) / 2), 2))))
                   END AS distance_km,
                   (SELECT CASE WHEN f.status = 'ACCEPTED' THEN 'FRIENDS'
                                WHEN f.requester_id = :me THEN 'REQUEST_SENT'
                                ELSE 'REQUEST_RECEIVED' END
                    FROM friendships f
                    WHERE (f.requester_id = :me AND f.addressee_id = u.id)
                       OR (f.requester_id = u.id AND f.addressee_id = :me)
                    LIMIT 1) AS relationship
            FROM users u
            LEFT JOIN user_locations l ON l.user_id = u.id
            LEFT JOIN countries c ON c.id = l.country_id
            LEFT JOIN regions r ON r.id = l.region_id
            WHERE u.listed = TRUE
              AND u.id <> :me
              AND NOT EXISTS (SELECT 1 FROM bans b WHERE b.user_id = u.id AND b.lifted_at IS NULL)
              %s
            """;

    private static final String NAME_FILTER = """
            AND (lower(u.username) LIKE :like ESCAPE '\\' OR lower(u.first_name) LIKE :like ESCAPE '\\')
            """;

    /** What to filter and sort by. Built from an enum and fixed text only, never from request values. */
    public record Query(Long me, String text, PeopleScope scope, Double centerLat, Double centerLng, double radiusKm,
                        String countryCode, String regionCode, Double maxDistanceKm, List<Long> interests,
                        boolean friendsOnly, boolean onlineOnly, Set<Long> online, int page, int size) {
    }

    private final JdbcClient jdbc;

    public PeopleRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResponse<PersonResponse> find(Query q) {
        String inner = INNER.formatted(q.text() == null ? "" : NAME_FILTER);
        String scope = switch (q.scope()) {
            case ALL -> "TRUE";
            case NEARBY -> "p.distance_km IS NOT NULL AND p.distance_km <= :radius";
            case ZONE -> "TRUE";
            case FRIENDS -> "p.relationship = 'FRIENDS'";
            case ONLINE -> "p.show_online AND p.id IN (:online)";
        };
        StringBuilder extra = new StringBuilder();
        if (q.countryCode() != null) {
            extra.append(" AND p.country_code = :country");
            if (q.regionCode() != null) {
                extra.append(" AND p.region_code = :region");
            }
        }
        if (q.maxDistanceKm() != null) {
            extra.append(" AND p.distance_km IS NOT NULL AND p.distance_km <= :maxKm");
        }
        if (!q.interests().isEmpty()) {
            extra.append(" AND EXISTS (SELECT 1 FROM user_interests ui WHERE ui.user_id = p.id AND ui.category_id IN (:interests))");
        }
        if (q.friendsOnly()) {
            extra.append(" AND p.relationship = 'FRIENDS'");
        }
        if (q.onlineOnly()) {
            extra.append(" AND p.show_online AND p.id IN (:online)");
        }
        scope = scope + extra;
        String order = q.scope() == PeopleScope.NEARBY || q.maxDistanceKm() != null
                ? "p.distance_km, p.id"
                : "CASE WHEN p.show_online AND p.id IN (:online) THEN 0 ELSE 1 END, lower(p.username), p.id";

        // An empty IN () is not valid SQL; no real id is negative.
        List<Long> online = q.online().isEmpty() ? List.of(-1L) : new ArrayList<>(q.online());

        List<PersonResponse> content = bind(jdbc.sql("SELECT p.* FROM (" + inner + ") p WHERE " + scope
                        + " ORDER BY " + order + " LIMIT :limit OFFSET :offset"), q, online)
                .param("limit", q.size())
                .param("offset", (long) q.page() * q.size())
                .query((rs, row) -> new PersonResponse(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("first_name"),
                        rs.getString("profile_image_url"),
                        rs.getString("country_code"),
                        rs.getString("country_name"),
                        rs.getString("region_name"),
                        (Double) rs.getObject("lat"),
                        (Double) rs.getObject("lng"),
                        rs.getObject("distance_km") == null ? null : Math.round(rs.getDouble("distance_km") * 10) / 10.0,
                        rs.getBoolean("show_online") && q.online().contains(rs.getLong("id")),
                        rs.getString("relationship") == null ? Relationship.NONE : Relationship.valueOf(rs.getString("relationship"))))
                .list();

        long total = bind(jdbc.sql("SELECT count(*) FROM (" + inner + ") p WHERE " + scope), q, online)
                .query(Long.class)
                .single();
        return PageResponse.of(content, q.page(), q.size(), total);
    }

    private JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, Query q, List<Long> online) {
        statement = statement
                .param("me", q.me())
                .param("hasCenter", q.centerLat() != null)
                .param("centerLat", q.centerLat() == null ? 0.0 : q.centerLat())
                .param("centerLng", q.centerLng() == null ? 0.0 : q.centerLng())
                .param("radius", q.radiusKm())
                .param("online", online);
        if (q.text() != null) {
            statement = statement.param("like", "%" + escapeLike(q.text().toLowerCase()) + "%");
        }
        if (q.countryCode() != null) {
            statement = statement.param("country", q.countryCode().toUpperCase());
            if (q.regionCode() != null) {
                statement = statement.param("region", q.regionCode());
            }
        }
        if (q.maxDistanceKm() != null) {
            statement = statement.param("maxKm", q.maxDistanceKm());
        }
        if (!q.interests().isEmpty()) {
            statement = statement.param("interests", q.interests());
        }
        return statement;
    }

    /** Typing "%" or "_" in the search box finds those characters instead of acting as wildcards. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
