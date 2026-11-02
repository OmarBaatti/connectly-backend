package com.connectly.social;

import com.connectly.user.UserSummary;

import java.time.Instant;

/**
 * A friendship in any state. {@code user} is the other person. {@code direction} is
 * {@code OUTGOING} when the caller asked, {@code INCOMING} when the other person did.
 */
public record FriendRequestResponse(
        Long id,
        UserSummary user,
        FriendshipStatus status,
        Direction direction,
        Instant createdAt) {

    public enum Direction {
        INCOMING,
        OUTGOING
    }
}
