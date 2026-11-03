package com.connectly.live;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The connected browsers: who they are and which room each one is looking at. Kept in memory, like presence and the
 * rate limiter; a second server would need a shared broker. Every message sent is a tiny JSON notice
 * ("room 7 changed") and never user content.
 */
@Component
public class LiveHub {

    private static final Logger log = LoggerFactory.getLogger(LiveHub.class);

    /** A slow browser may take this long to accept a notice, and have this many bytes queued, before it is dropped. */
    private static final int SEND_TIME_LIMIT_MS = 5_000;
    private static final int BUFFER_LIMIT_BYTES = 64 * 1024;

    static final class Client {
        final WebSocketSession session;
        final Long userId;
        volatile Long roomId;

        Client(WebSocketSession session, Long userId) {
            this.session = session;
            this.userId = userId;
        }
    }

    private final Map<String, Client> clients = new ConcurrentHashMap<>();

    /** Starts serving a browser that has proven who it is. */
    public void register(WebSocketSession session, Long userId) {
        var safe = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_LIMIT_BYTES);
        clients.put(session.getId(), new Client(safe, userId));
    }

    public void unregister(WebSocketSession session) {
        clients.remove(session.getId());
    }

    public boolean isRegistered(WebSocketSession session) {
        return clients.containsKey(session.getId());
    }

    /** Remembers the one room this browser is looking at (null for none); it is told when that room changes. */
    public void watch(WebSocketSession session, Long roomId) {
        Client client = clients.get(session.getId());
        if (client != null) {
            client.roomId = roomId;
        }
    }

    public Long userOf(WebSocketSession session) {
        Client client = clients.get(session.getId());
        return client == null ? null : client.userId;
    }

    public int connections() {
        return clients.size();
    }

    public void roomChanged(Long roomId) {
        String notice = "{\"type\":\"room\",\"roomId\":" + roomId + "}";
        clients.values().stream().filter(c -> roomId.equals(c.roomId)).forEach(c -> send(c, notice));
    }

    public void conversationChanged(Long conversationId, Collection<Long> participants) {
        String notice = "{\"type\":\"conversation\",\"conversationId\":" + conversationId + "}";
        toUsers(participants, notice);
    }

    public void usersNotified(Set<Long> userIds) {
        toUsers(userIds, "{\"type\":\"notifications\"}");
    }

    private void toUsers(Collection<Long> userIds, String notice) {
        clients.values().stream().filter(c -> userIds.contains(c.userId)).forEach(c -> send(c, notice));
    }

    private void send(Client client, String notice) {
        try {
            client.session.sendMessage(new TextMessage(notice));
        } catch (IOException | RuntimeException e) {
            // A browser that cannot take a notice is dropped; it reconnects and falls back to polling meanwhile.
            log.debug("dropping live connection {}: {}", client.session.getId(), e.toString());
            clients.remove(client.session.getId());
            try {
                client.session.close(CloseStatus.SESSION_NOT_RELIABLE);
            } catch (IOException | RuntimeException ignored) {
                // already gone
            }
        }
    }
}
