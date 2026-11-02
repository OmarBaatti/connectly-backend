package com.connectly.chat;

import com.connectly.common.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Only the two participants can see a conversation. Everyone else gets "not found", the same
 * answer as for an id that does not exist, so ids cannot be used to discover private chats.
 */
@Component
@RequiredArgsConstructor
public class ConversationAccess {

    private final ConversationRepository conversationRepository;

    public Conversation require(Long userId, Long conversationId) {
        return conversationRepository.findById(conversationId)
                .filter(c -> c.getUserOne().getId().equals(userId) || c.getUserTwo().getId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Conversation not found"));
    }
}
