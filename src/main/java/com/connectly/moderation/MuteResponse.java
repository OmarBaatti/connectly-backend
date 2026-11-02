package com.connectly.moderation;

import com.connectly.user.UserSummary;

import java.time.Instant;

public record MuteResponse(
        Long id,
        UserSummary user,
        UserSummary mutedBy,
        String reason,
        Instant createdAt,
        Instant expiresAt,
        boolean active) {

    public static MuteResponse from(Mute mute) {
        return new MuteResponse(
                mute.getId(),
                UserSummary.from(mute.getUser()),
                UserSummary.from(mute.getMutedBy()),
                mute.getReason(),
                mute.getCreatedAt(),
                mute.getExpiresAt(),
                mute.getExpiresAt().isAfter(Instant.now()));
    }
}
