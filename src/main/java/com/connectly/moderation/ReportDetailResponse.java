package com.connectly.moderation;

import com.connectly.user.UserSummary;

import java.time.Instant;

/** A report as a moderator sees it: the reason, the reporter and the reported message itself. */
public record ReportDetailResponse(
        Long id,
        ReportStatus status,
        String reason,
        Instant createdAt,
        UserSummary reporter,
        ReportedMessage message,
        long reportsOnMessage,
        UserSummary handledBy,
        Instant handledAt) {

    public enum Kind {
        ROOM,
        DIRECT
    }

    /**
     * The message that was reported. It is still shown after deletion ({@code deleted}) so the
     * moderator can see what was actually said.
     */
    public record ReportedMessage(
            Long id,
            Kind kind,
            Long roomId,
            Long conversationId,
            String content,
            Instant createdAt,
            boolean deleted,
            UserSummary sender) {
    }
}
