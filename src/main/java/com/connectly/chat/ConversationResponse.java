package com.connectly.chat;

import com.connectly.user.UserSummary;

import java.time.Instant;

/** A private chat as seen by one participant: who it is with and how it last moved. */
public record ConversationResponse(
        Long id,
        UserSummary with,
        LastMessage lastMessage,
        Instant lastActivityAt,
        /** Messages from the other person that this user has not opened yet. */
        long unreadCount) {

    public record LastMessage(String content, Instant createdAt, boolean fromMe) {
    }
}
