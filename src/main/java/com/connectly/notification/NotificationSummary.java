package com.connectly.notification;

import java.time.Instant;

/**
 * What needs the caller's attention, as numbers and one date: enough for a badge and a short list, cheap enough to ask
 * every few seconds.
 *
 * @param unreadMessages        private messages from others that have not been opened
 * @param unreadConversations   how many conversations those messages are spread over
 * @param incomingFriendRequests friend requests waiting for an answer
 * @param mutedUntil            when an active mute ends, or null when the caller is not muted
 */
public record NotificationSummary(long unreadMessages, long unreadConversations, long incomingFriendRequests,
                                  Instant mutedUntil) {
}
