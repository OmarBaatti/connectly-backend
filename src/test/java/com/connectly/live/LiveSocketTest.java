package com.connectly.live;

import com.connectly.moderation.BanRepository;
import com.connectly.presence.PresenceService;
import com.connectly.security.JwtService;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The socket's rules without a network: who may connect, what they may say, and who is told what. */
class LiveSocketTest {

    JwtService jwt = mock(JwtService.class);
    UserRepository users = mock(UserRepository.class);
    BanRepository bans = mock(BanRepository.class);
    PresenceService presence = mock(PresenceService.class);
    LiveHub hub = new LiveHub();
    LiveSocketHandler handler;

    @BeforeEach
    void setUp() {
        handler = new LiveSocketHandler(hub, jwt, users, bans, presence, JsonMapper.builder().build());
        when(jwt.parseUserId("good")).thenReturn(Optional.of(7L));
        when(jwt.parseUserId("other")).thenReturn(Optional.of(8L));
        for (long id : new long[]{7L, 8L}) {
            User user = mock(User.class);
            when(user.getId()).thenReturn(id);
            when(users.findById(id)).thenReturn(Optional.of(user));
        }
    }

    private WebSocketSession session(String id) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    private WebSocketSession connected(String id, String token) throws Exception {
        WebSocketSession session = session(id);
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"auth\",\"token\":\"" + token + "\"}"));
        return session;
    }

    private static List<String> sent(WebSocketSession session) throws IOException {
        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(session, org.mockito.Mockito.atLeast(0)).sendMessage(captor.capture());
        return captor.getAllValues().stream().map(TextMessage::getPayload).toList();
    }

    @Test
    void aValidTokenIsAcceptedAndTheBrowserIsToldSoAndMarkedOnline() throws Exception {
        WebSocketSession session = connected("a", "good");

        assertThat(hub.isRegistered(session)).isTrue();
        assertThat(sent(session)).containsExactly("{\"type\":\"ready\"}");
        verify(presence).touch(7L);
    }

    @Test
    void anythingBeforeAuthenticatingEndsTheConnection() throws Exception {
        WebSocketSession session = session("a");

        handler.handleTextMessage(session, new TextMessage("{\"type\":\"watch\",\"roomId\":1}"));

        verify(session).close(CloseStatus.POLICY_VIOLATION.withReason("auth first"));
        assertThat(hub.isRegistered(session)).isFalse();
    }

    @Test
    void aBadTokenEndsTheConnection() throws Exception {
        WebSocketSession session = connected("a", "forged");

        verify(session).close(CloseStatus.POLICY_VIOLATION.withReason("unauthorized"));
        assertThat(hub.isRegistered(session)).isFalse();
    }

    @Test
    void aBannedUserIsRefused() throws Exception {
        when(bans.existsByUserIdAndLiftedAtIsNull(7L)).thenReturn(true);

        WebSocketSession session = connected("a", "good");

        verify(session).close(CloseStatus.POLICY_VIOLATION.withReason("unauthorized"));
        verify(presence, never()).touch(any());
    }

    @Test
    void onlyTheBrowsersWatchingARoomAreToldWhenItChanges() throws Exception {
        WebSocketSession watching = connected("a", "good");
        WebSocketSession elsewhere = connected("b", "other");
        WebSocketSession idle = connected("c", "good");
        handler.handleTextMessage(watching, new TextMessage("{\"type\":\"watch\",\"roomId\":5}"));
        handler.handleTextMessage(elsewhere, new TextMessage("{\"type\":\"watch\",\"roomId\":6}"));

        hub.roomChanged(5L);

        assertThat(sent(watching)).contains("{\"type\":\"room\",\"roomId\":5}");
        assertThat(sent(elsewhere)).doesNotContain("{\"type\":\"room\",\"roomId\":5}");
        assertThat(sent(idle)).doesNotContain("{\"type\":\"room\",\"roomId\":5}");
    }

    @Test
    void watchingANewRoomStopsWatchingTheOldOne() throws Exception {
        WebSocketSession session = connected("a", "good");
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"watch\",\"roomId\":5}"));
        handler.handleTextMessage(session, new TextMessage("{\"type\":\"watch\",\"roomId\":6}"));

        hub.roomChanged(5L);

        assertThat(sent(session)).doesNotContain("{\"type\":\"room\",\"roomId\":5}");
    }

    @Test
    void aConversationChangeReachesBothParticipantsOnlyAndOnAnyOfTheirTabs() throws Exception {
        WebSocketSession firstTab = connected("a", "good");
        WebSocketSession secondTab = connected("b", "good");
        WebSocketSession stranger = connected("c", "other");

        hub.conversationChanged(42L, List.of(7L, 9L));

        assertThat(sent(firstTab)).contains("{\"type\":\"conversation\",\"conversationId\":42}");
        assertThat(sent(secondTab)).contains("{\"type\":\"conversation\",\"conversationId\":42}");
        assertThat(sent(stranger)).doesNotContain("{\"type\":\"conversation\",\"conversationId\":42}");
    }

    @Test
    void notificationsGoToTheNamedPeopleOnly() throws Exception {
        WebSocketSession addressee = connected("a", "good");
        WebSocketSession other = connected("b", "other");

        hub.usersNotified(Set.of(7L));

        assertThat(sent(addressee)).contains("{\"type\":\"notifications\"}");
        assertThat(sent(other)).doesNotContain("{\"type\":\"notifications\"}");
    }

    @Test
    void aPingAnswersAndKeepsTheUserOnline() throws Exception {
        WebSocketSession session = connected("a", "good");

        handler.handleTextMessage(session, new TextMessage("{\"type\":\"ping\"}"));

        assertThat(sent(session)).contains("{\"type\":\"pong\"}");
        verify(presence, org.mockito.Mockito.times(2)).touch(7L);
    }

    @Test
    void unknownNoticesAreIgnoredSoANewerBrowserCanTalkToThisServer() throws Exception {
        WebSocketSession session = connected("a", "good");

        handler.handleTextMessage(session, new TextMessage("{\"type\":\"typing\"}"));

        verify(session, never()).close(any());
    }

    @Test
    void garbageAndOversizedMessagesEndTheConnection() throws Exception {
        WebSocketSession garbage = connected("a", "good");
        handler.handleTextMessage(garbage, new TextMessage("not json"));
        verify(garbage).close(CloseStatus.BAD_DATA);

        WebSocketSession big = connected("b", "good");
        handler.handleTextMessage(big, new TextMessage("x".repeat(LiveSocketHandler.MAX_MESSAGE_CHARS + 1)));
        verify(big).close(CloseStatus.TOO_BIG_TO_PROCESS);
    }

    @Test
    void aBrowserThatCannotTakeANoticeIsDroppedAndTheOthersStillGetIt() throws Exception {
        WebSocketSession broken = connected("a", "good");
        WebSocketSession healthy = connected("b", "good");
        doThrow(new IOException("closed")).when(broken).sendMessage(eq(new TextMessage("{\"type\":\"notifications\"}")));

        hub.usersNotified(Set.of(7L));

        assertThat(hub.isRegistered(broken)).isFalse();
        assertThat(sent(healthy)).contains("{\"type\":\"notifications\"}");
    }

    @Test
    void closingForgetsTheBrowser() throws Exception {
        WebSocketSession session = connected("a", "good");

        handler.afterConnectionClosed(session, CloseStatus.NORMAL);

        assertThat(hub.connections()).isZero();
    }
}
