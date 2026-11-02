package com.connectly.chat;

import java.time.Instant;

public record MessageResponse(
        Long id,
        Long roomId,
        String content,
        Instant createdAt,
        Instant editedAt,
        AuthorResponse author) {
}
