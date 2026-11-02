package com.connectly.chat;

/** An interest category and the id of its (global) chat room. */
public record CategoryResponse(Long id, String name, String description, Long roomId) {
}
