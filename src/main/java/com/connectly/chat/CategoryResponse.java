package com.connectly.chat;

/** An interest category with its icon (an uploaded image, else an emoji) and the id of its (global) chat room. */
public record CategoryResponse(Long id, String name, String description, String emoji, String imageUrl, Long roomId) {
}
