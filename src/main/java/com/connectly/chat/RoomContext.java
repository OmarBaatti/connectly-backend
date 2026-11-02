package com.connectly.chat;

import org.hibernate.Hibernate;

/**
 * What the badge rules need to know about a room. {@code countryId} is set for country rooms,
 * region rooms and per-country interest rooms; {@code regionId} only for region rooms.
 */
public record RoomContext(RoomType type, Long countryId, Long regionId) {

    public static RoomContext of(ChatRoom room) {
        // The room may be a lazy proxy, which would not match instanceof on its subclasses.
        ChatRoom actual = (ChatRoom) Hibernate.unproxy(room);
        if (actual instanceof CountryChatRoom country) {
            return new RoomContext(RoomType.COUNTRY, country.getCountry().getId(), null);
        }
        if (actual instanceof RegionChatRoom region) {
            return new RoomContext(RoomType.REGION, region.getRegion().getCountry().getId(), region.getRegion().getId());
        }
        if (actual instanceof InterestChatRoom interest) {
            Long countryId = interest.getCountry() == null ? null : interest.getCountry().getId();
            return new RoomContext(RoomType.INTEREST, countryId, null);
        }
        return new RoomContext(RoomType.GLOBAL, null, null);
    }
}
