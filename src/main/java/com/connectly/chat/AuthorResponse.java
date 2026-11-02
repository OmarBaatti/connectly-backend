package com.connectly.chat;

/** The message author as other people see them: identity plus the room-relative badge. */
public record AuthorResponse(Long id, String username, String profileImageUrl, Badge badge) {
}
