package com.connectly.chat;

import com.connectly.common.ForbiddenException;
import com.connectly.social.FriendshipRepository;
import com.connectly.social.FriendshipStatus;
import com.connectly.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Who may write to whom. A user who turned off "allow messages from strangers" can only be messaged by
 * friends and by people they wrote to first, so answering someone you contacted is always possible.
 */
@Component
@RequiredArgsConstructor
public class MessagePolicy {

    private final FriendshipRepository friendships;
    private final ConversationRepository conversations;
    private final DirectMessageRepository messages;

    public boolean allows(Long senderId, User recipient) {
        if (recipient.isAllowStrangerMessages()) {
            return true;
        }
        boolean friends = friendships.findBetween(senderId, recipient.getId())
                .filter(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .isPresent();
        return friends || recipientWroteFirst(senderId, recipient.getId());
    }

    public void require(Long senderId, User recipient) {
        if (!allows(senderId, recipient)) {
            throw new ForbiddenException("This person only accepts messages from friends. Send a friend request first.");
        }
    }

    private boolean recipientWroteFirst(Long senderId, Long recipientId) {
        Long low = Math.min(senderId, recipientId);
        Long high = Math.max(senderId, recipientId);
        return conversations.findByUserOneIdAndUserTwoId(low, high)
                .map(c -> messages.existsBySenderIdAndConversationId(recipientId, c.getId()))
                .orElse(false);
    }
}
