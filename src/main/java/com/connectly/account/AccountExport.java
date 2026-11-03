package com.connectly.account;

import com.connectly.user.LocationMode;
import com.connectly.user.Role;

import java.time.Instant;
import java.util.List;

/**
 * Everything the platform holds about one person, as they may download it. The real coordinates are included because
 * they are the person's own data; they are never part of any response about someone else.
 */
public record AccountExport(
        Instant exportedAt,
        Profile profile,
        Location location,
        List<Friend> friends,
        List<RoomMessage> roomMessages,
        List<DirectMessage> directMessages,
        List<Reaction> reactionsGiven) {

    public record Profile(Long id, String email, String username, String firstName, String lastName, Role role,
                          Instant registeredAt, String profileImageUrl, boolean listed, boolean showOnline,
                          boolean allowStrangerMessages) {
    }

    public record Location(LocationMode mode, String countryCode, String countryName, String regionName,
                           Double realLatitude, Double realLongitude, Double publicLatitude, Double publicLongitude,
                           Instant updatedAt) {
    }

    /** A friendship or a request, with who asked. */
    public record Friend(String username, String status, String direction, Instant since) {
    }

    public record RoomMessage(Long id, String room, String content, Instant createdAt, Instant editedAt, boolean deleted) {
    }

    public record DirectMessage(Long id, String with, String content, Instant createdAt, Instant editedAt, boolean deleted) {
    }

    public record Reaction(Long messageId, String emoji, Instant createdAt) {
    }
}
