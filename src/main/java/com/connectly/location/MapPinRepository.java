package com.connectly.location;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * People on the map, grouped on a grid in the database, so the client gets a few hundred pins however many
 * users there are. Only {@code SHIFTED} users appear, only at their stored shifted point, banned users are
 * left out and so is the viewer (who draws their own pin).
 */
@Repository
public class MapPinRepository {

    /** The most pins one answer holds. A view that would need more is zoomed out too far for individual pins anyway. */
    static final int MAX_PINS = 500;

    private static final String SQL = """
            SELECT count(*) AS n,
                   avg(l.public_latitude) AS lat,
                   avg(l.public_longitude) AS lng,
                   min(u.id) AS user_id,
                   min(u.username) AS username,
                   min(u.profile_image_url) AS image
            FROM user_locations l
            JOIN users u ON u.id = l.user_id
            WHERE l.mode = 'SHIFTED'
              AND l.public_latitude IS NOT NULL
              AND l.public_latitude BETWEEN :south AND :north
              AND %s
              AND u.id <> :viewerId
              AND NOT EXISTS (SELECT 1 FROM bans b WHERE b.user_id = u.id AND b.lifted_at IS NULL)
            GROUP BY floor(l.public_longitude / :cell), floor(l.public_latitude / :cell)
            ORDER BY n DESC, user_id
            LIMIT :limit
            """;

    /** The most people one answer to {@link #points} holds; beyond it the map would need server-side grouping again. */
    static final int MAX_POINTS = 20_000;

    private static final String POINTS_SQL = """
            SELECT u.id, u.username, u.profile_image_url, l.public_latitude AS lat, l.public_longitude AS lng
            FROM user_locations l
            JOIN users u ON u.id = l.user_id
            WHERE l.mode = 'SHIFTED'
              AND l.public_latitude IS NOT NULL
              AND l.public_longitude IS NOT NULL
              AND u.id <> :viewerId
              AND NOT EXISTS (SELECT 1 FROM bans b WHERE b.user_id = u.id AND b.lifted_at IS NULL)
            ORDER BY u.id
            LIMIT :limit
            """;

    private final JdbcClient jdbc;

    public MapPinRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Everyone who shows an approximate position, ungrouped. */
    public List<MapPoint> points(Long viewerId) {
        return jdbc.sql(POINTS_SQL)
                .param("viewerId", viewerId)
                .param("limit", MAX_POINTS)
                .query((rs, row) -> new MapPoint(rs.getLong("id"), rs.getString("username"), rs.getString("profile_image_url"), rs.getDouble("lat"), rs.getDouble("lng")))
                .list();
    }

    public List<MapPin> pins(Long viewerId, double west, double south, double east, double north, double cellDegrees) {
        // A view that crosses the date line has its west edge east of its east edge.
        String longitude = west <= east
                ? "l.public_longitude BETWEEN :west AND :east"
                : "(l.public_longitude >= :west OR l.public_longitude <= :east)";
        return jdbc.sql(SQL.formatted(longitude))
                .param("viewerId", viewerId)
                .param("west", west)
                .param("east", east)
                .param("south", south)
                .param("north", north)
                .param("cell", cellDegrees)
                .param("limit", MAX_PINS)
                .query((rs, row) -> {
                    long count = rs.getLong("n");
                    MapPin.PinUser user = count == 1
                            ? new MapPin.PinUser(rs.getLong("user_id"), rs.getString("username"), rs.getString("image"))
                            : null;
                    return new MapPin(rs.getDouble("lat"), rs.getDouble("lng"), count, user);
                })
                .list();
    }
}
