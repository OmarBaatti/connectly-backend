package com.connectly.user;

import com.connectly.location.PublicLocation;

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
        PublicLocation location) {
}
