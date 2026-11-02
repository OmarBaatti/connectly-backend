package com.connectly.chat;

/** How many people reacted to a message with one emoji, and whether the viewer is one of them. */
public record ReactionCount(String emoji, long count, boolean reactedByMe) {
}
