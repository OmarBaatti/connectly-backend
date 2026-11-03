package com.connectly.user;

import com.connectly.location.PublicLocation;
import com.connectly.social.Relationship;

import java.time.Instant;

/**
 * What other users see: no email, no last name, and a location trimmed to the owner's chosen
 * privacy mode ({@code location} is null for anonymous users).
 */
public record PublicUserResponse(
        Long id,
        String username,
        String firstName,
        String profileImageUrl,
        Role role,
        Instant registeredAt,
        PublicLocation location,
        /** Whether they are online right now; false when they hide it. */
        boolean online,
        /** How the viewer is connected to them. */
        Relationship relationship,
        /** Whether the viewer may start a private chat with them (they accept strangers, or are friends). */
        boolean canMessage,
        /** The subjects they are interested in. */
        java.util.List<com.connectly.interest.InterestResponse> interests) {
}
