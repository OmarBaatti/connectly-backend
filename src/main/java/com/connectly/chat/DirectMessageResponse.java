package com.connectly.chat;

import com.connectly.user.UserSummary;

import java.time.Instant;
import java.util.List;

public record DirectMessageResponse(
        Long id,
        Long conversationId,
        String content,
        Instant createdAt,
        Instant editedAt,
        UserSummary sender,
        List<ReactionCount> reactions,
        /** The message this one answers, or null. */
        ReplyPreview replyTo) {
}
