package com.connectly.chat;

import java.time.Instant;
import java.util.List;

public record MessageResponse(
        Long id,
        Long roomId,
        String content,
        Instant createdAt,
        Instant editedAt,
        AuthorResponse author,
        List<ReactionCount> reactions,
        /** The message this one answers, or null. */
        ReplyPreview replyTo) {
}
