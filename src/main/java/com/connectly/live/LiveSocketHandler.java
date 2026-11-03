package com.connectly.live;

import com.connectly.moderation.BanRepository;
import com.connectly.presence.PresenceService;
import com.connectly.security.JwtService;
import com.connectly.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The socket at {@code /ws}. The browser cannot set an Authorization header on a WebSocket and a token in the URL ends
 * up in logs, so it proves who it is with a first message, {@code {"type":"auth","token":"..."}}, within a few
 * seconds. After that it may say which room it is looking at ({@code watch}) and keep itself marked online
 * ({@code ping}). Anything else, or anything before authenticating, ends the connection.
 */
@Component
public class LiveSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(LiveSocketHandler.class);

    static final int AUTH_WINDOW_SECONDS = 5;
    static final int MAX_MESSAGE_CHARS = 2_000;

    private final LiveHub hub;
    private final JwtService jwtService;
    private final UserRepository users;
    private final BanRepository bans;
    private final PresenceService presence;
    private final JsonMapper json;
    private final ScheduledExecutorService timers = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "live-auth-timeout");
        thread.setDaemon(true);
        return thread;
    });

    public LiveSocketHandler(LiveHub hub, JwtService jwtService, UserRepository users, BanRepository bans,
                             PresenceService presence, JsonMapper json) {
        this.hub = hub;
        this.jwtService = jwtService;
        this.users = users;
        this.bans = bans;
        this.presence = presence;
        this.json = json;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        timers.schedule(() -> {
            if (session.isOpen() && !hub.isRegistered(session)) {
                close(session, CloseStatus.POLICY_VIOLATION.withReason("auth timeout"));
            }
        }, AUTH_WINDOW_SECONDS, TimeUnit.SECONDS);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        if (message.getPayloadLength() > MAX_MESSAGE_CHARS) {
            close(session, CloseStatus.TOO_BIG_TO_PROCESS);
            return;
        }
        JsonNode node;
        try {
            node = json.readTree(message.getPayload());
        } catch (RuntimeException e) {
            close(session, CloseStatus.BAD_DATA);
            return;
        }
        String type = node.path("type").asString("");

        if (!hub.isRegistered(session)) {
            if (type.equals("auth")) {
                authenticate(session, node.path("token").asString(""));
            } else {
                close(session, CloseStatus.POLICY_VIOLATION.withReason("auth first"));
            }
            return;
        }

        switch (type) {
            case "watch" -> hub.watch(session, node.path("roomId").isIntegralNumber() ? node.path("roomId").asLong() : null);
            case "ping" -> {
                presence.touch(hub.userOf(session));
                session.sendMessage(new TextMessage("{\"type\":\"pong\"}"));
            }
            default -> {
                // Unknown notices are ignored so a newer browser can talk to an older server.
            }
        }
    }

    private void authenticate(WebSocketSession session, String token) throws IOException {
        var userId = jwtService.parseUserId(token)
                .flatMap(users::findById)
                .filter(user -> !bans.existsByUserIdAndLiftedAtIsNull(user.getId()))
                .map(user -> user.getId());
        if (userId.isEmpty()) {
            close(session, CloseStatus.POLICY_VIOLATION.withReason("unauthorized"));
            return;
        }
        hub.register(session, userId.get());
        presence.touch(userId.get());
        session.sendMessage(new TextMessage("{\"type\":\"ready\"}"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        hub.unregister(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("live connection {} failed: {}", session.getId(), exception.toString());
        hub.unregister(session);
    }

    private void close(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (IOException | RuntimeException ignored) {
            // already closed
        }
    }
}
