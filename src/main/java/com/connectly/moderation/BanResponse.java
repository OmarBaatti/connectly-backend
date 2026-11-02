package com.connectly.moderation;

import com.connectly.user.UserSummary;

import java.time.Instant;

public record BanResponse(
        Long id,
        UserSummary user,
        UserSummary bannedBy,
        String reason,
        Instant createdAt,
        Instant liftedAt,
        boolean active) {

    public static BanResponse from(Ban ban) {
        return new BanResponse(
                ban.getId(),
                UserSummary.from(ban.getUser()),
                UserSummary.from(ban.getBannedBy()),
                ban.getReason(),
                ban.getCreatedAt(),
                ban.getLiftedAt(),
                ban.getLiftedAt() == null);
    }
}
