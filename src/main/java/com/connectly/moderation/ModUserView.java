package com.connectly.moderation;

import com.connectly.user.Role;

import java.time.Instant;

/**
 * A user as moderators see them when deciding what to do: current sanctions and how many open
 * reports concern their messages. No email or real name.
 */
public record ModUserView(
        Long id,
        String username,
        Role role,
        Instant registeredAt,
        boolean banned,
        Instant mutedUntil,
        long openReports) {
}
