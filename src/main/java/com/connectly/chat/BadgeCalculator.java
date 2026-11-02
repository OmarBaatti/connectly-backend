package com.connectly.chat;

import java.util.Objects;

/**
 * The badge rules, as a pure function of the room and the author's location:
 * <pre>
 * room                       author                         badge
 * -------------------------  -----------------------------  ----------------------------
 * country room (or per-      anonymous                      Foreigner
 *   country interest room)   same country                   Connational
 *                            other country                  Foreigner
 * region room                anonymous                      Foreigner
 *                            same region                    Local
 *                            same country, other region     demonym ("Italian")
 *                            other country                  Foreigner
 * global / global interest   anonymous                      Anonymous
 *                            anyone else                    demonym
 * </pre>
 * Computed when messages are read, never stored, so an author who later goes anonymous is
 * hidden in their old messages too.
 */
public final class BadgeCalculator {

    private BadgeCalculator() {
    }

    public static Badge badgeFor(RoomContext room, AuthorContext author) {
        boolean countryScoped = room.type() == RoomType.COUNTRY
                || room.type() == RoomType.REGION
                || (room.type() == RoomType.INTEREST && room.countryId() != null);

        if (!countryScoped) {
            return author.hidesLocation() ? Badge.ANONYMOUS : Badge.demonym(author.demonym());
        }
        if (author.hidesLocation() || !Objects.equals(author.countryId(), room.countryId())) {
            return Badge.FOREIGNER;
        }
        if (room.type() == RoomType.REGION) {
            return Objects.equals(author.regionId(), room.regionId()) ? Badge.LOCAL : Badge.demonym(author.demonym());
        }
        return Badge.CONNATIONAL;
    }
}
