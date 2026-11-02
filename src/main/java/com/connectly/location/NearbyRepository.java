package com.connectly.location;

import com.connectly.common.PageResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * "People near me" as native SQL: the haversine distance is computed in the database, filtered
 * by radius and sorted nearest first. Only users in {@code SHIFTED} mode appear, and only at
 * their stored shifted point; banned users are left out.
 */
@Repository
public class NearbyRepository {

    private static final String FROM = """
            FROM (
                SELECT u.id, u.username, u.first_name, u.profile_image_url,
                       l.public_latitude AS lat, l.public_longitude AS lng,
                       2 * 6371.0088 * asin(sqrt(least(1.0,
                           power(sin(radians(l.public_latitude - :lat) / 2), 2)
                           + cos(radians(:lat)) * cos(radians(l.public_latitude))
                             * power(sin(radians(l.public_longitude - :lng) / 2), 2)))) AS distance_km
                FROM user_locations l
                JOIN users u ON u.id = l.user_id
                WHERE l.mode = 'SHIFTED'
                  AND l.public_latitude IS NOT NULL
                  AND u.id <> :userId
                  AND NOT EXISTS (SELECT 1 FROM bans b WHERE b.user_id = u.id AND b.lifted_at IS NULL)
            ) near
            WHERE near.distance_km <= :radius
            """;

    private final JdbcClient jdbc;

    public NearbyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public PageResponse<NearbyUserResponse> findNear(Long userId, GeoPoint center, double radiusKm, int page, int size) {
        List<NearbyUserResponse> content = jdbc.sql("""
                        SELECT near.id, near.username, near.first_name, near.profile_image_url,
                               near.lat, near.lng, near.distance_km
                        """ + FROM + """
                        ORDER BY near.distance_km, near.id
                        LIMIT :limit OFFSET :offset
                        """)
                .param("lat", center.latitude())
                .param("lng", center.longitude())
                .param("userId", userId)
                .param("radius", radiusKm)
                .param("limit", size)
                .param("offset", (long) page * size)
                .query((rs, row) -> new NearbyUserResponse(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("first_name"),
                        rs.getString("profile_image_url"),
                        rs.getDouble("lat"),
                        rs.getDouble("lng"),
                        Math.round(rs.getDouble("distance_km") * 10) / 10.0))
                .list();

        long total = jdbc.sql("SELECT count(*) " + FROM)
                .param("lat", center.latitude())
                .param("lng", center.longitude())
                .param("userId", userId)
                .param("radius", radiusKm)
                .query(Long.class)
                .single();

        return PageResponse.of(content, page, size, total);
    }
}
