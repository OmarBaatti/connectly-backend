package com.connectly.live;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Things that changed, announced by the services once their transaction has committed. They carry no content on
 * purpose: a connected browser is told only that something is new and then asks the normal REST endpoints, so every
 * permission check stays where it already is and nothing private can leak through the socket.
 */
public final class LiveEvents {

    private LiveEvents() {
    }

    /** A message in a room was posted, edited or deleted, or its reactions changed. */
    public record RoomChanged(Long roomId) {
    }

    /** A private message or its reactions changed; both participants are told. */
    public record ConversationChanged(Long conversationId) {
    }

    /** Something that shows in these people's inbox or friend lists changed (a request, a friendship, a read). */
    public record UsersNotified(Set<Long> userIds) {

        public static UsersNotified of(Long... ids) {
            return new UsersNotified(new HashSet<>(Arrays.asList(ids)));
        }
    }
}
