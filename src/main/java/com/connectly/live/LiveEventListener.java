package com.connectly.live;

import com.connectly.chat.ConversationRepository;
import com.connectly.live.LiveEvents.ConversationChanged;
import com.connectly.live.LiveEvents.RoomChanged;
import com.connectly.live.LiveEvents.UsersNotified;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * Passes what the services announce on to the connected browsers. It runs after the transaction commits, so a
 * browser that is told and asks again always finds the change; if the transaction rolled back nothing is sent. Events
 * published outside a transaction are sent at once.
 */
@Component
@RequiredArgsConstructor
public class LiveEventListener {

    private final LiveHub hub;
    private final ConversationRepository conversations;

    @TransactionalEventListener(fallbackExecution = true)
    public void on(RoomChanged event) {
        hub.roomChanged(event.roomId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void on(ConversationChanged event) {
        conversations.findById(event.conversationId()).ifPresent(conversation ->
                hub.conversationChanged(event.conversationId(), List.of(conversation.getUserOne().getId(), conversation.getUserTwo().getId())));
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void on(UsersNotified event) {
        hub.usersNotified(event.userIds());
    }
}
