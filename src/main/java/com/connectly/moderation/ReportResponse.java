package com.connectly.moderation;

import java.time.Instant;

public record ReportResponse(
        Long id,
        Long messageId,
        String reason,
        ReportStatus status,
        Instant createdAt) {

    public static ReportResponse from(MessageReport report) {
        return new ReportResponse(report.getId(), report.getMessage().getId(), report.getReason(),
                report.getStatus(), report.getCreatedAt());
    }
}
