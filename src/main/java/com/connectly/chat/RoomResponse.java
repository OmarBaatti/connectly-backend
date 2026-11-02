package com.connectly.chat;

import java.time.Instant;

/** A room with the context needed to show it: where it is or what it is about, and how active. */
public record RoomResponse(
        Long id,
        String name,
        RoomType type,
        String countryCode,
        String countryName,
        String flagUrl,
        String regionName,
        String categoryName,
        long messageCount,
        Instant lastMessageAt) {
}
