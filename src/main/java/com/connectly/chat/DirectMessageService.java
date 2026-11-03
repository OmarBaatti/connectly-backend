package com.connectly.chat;

import com.connectly.live.LiveEvents;
import org.springframework.context.ApplicationEventPublisher;
import com.connectly.common.BadRequestException;
import com.connectly.common.CursorPage;
import com.connectly.common.ForbiddenException;
import com.connectly.common.NotFoundException;
import com.connectly.common.PageResponse;
import com.connectly.moderation.MuteGuard;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import com.connectly.user.UserSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Private conversations between two users. Anyone can message anyone who accepts strangers (the default), friends
 * can always message each other; only the two participants
 * can read a conversation. Moderators do not browse private chats: they only see a message that
 * a participant reported.
 */
@Service
@RequiredArgsConstructor
public class DirectMessageService {

    public record Opened(ConversationResponse conversation, boolean created) {
    }

    private final ConversationRepository conversationRepository;
    private final ConversationAccess conversationAccess;
    private final ConversationQueryRepository conversationQueries;
    private final DirectMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final MuteGuard muteGuard;
    private final ReactionService reactionService;
    private final MessagePolicy messagePolicy;
    private final ApplicationEventPublisher events;

    /** Finds the conversation with another user, creating it on first use. */
    @Transactional
    public Opened open(Long userId, Long otherId) {
        if (userId.equals(otherId)) {
            throw new BadRequestException("You cannot start a conversation with yourself");
        }
        User me = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
        User other = userRepository.findById(otherId).orElseThrow(() -> new NotFoundException("User not found"));
        // A pair is always stored with the smaller id first, so it can only exist once.
        User first = me.getId() < other.getId() ? me : other;
        User second = first == me ? other : me;

        var existing = conversationRepository.findByUserOneIdAndUserTwoId(first.getId(), second.getId());
        boolean created = existing.isEmpty();
        if (created) {
            messagePolicy.require(me.getId(), other);
        }
        Conversation conversation = existing.orElseGet(() -> conversationRepository.saveAndFlush(new Conversation(first, second)));
        ConversationResponse response = conversationQueries.findOne(userId, conversation.getId())
                .orElseThrow(() -> new NotFoundException("Conversation not found"));
        return new Opened(response, created);
    }

    @Transactional(readOnly = true)
    public PageResponse<ConversationResponse> inbox(Long userId, int page, int size) {
        return conversationQueries.findForUser(userId, page, size);
    }

    public DirectMessageResponse post(Long userId, Long conversationId, String content) {
        return post(userId, conversationId, content, null);
    }

    /** Posts a private message, optionally as the answer to another message of the same conversation. */
    @Transactional
    public DirectMessageResponse post(Long userId, Long conversationId, String content, Long replyToId) {
        Conversation conversation = conversationAccess.require(userId, conversationId);
        muteGuard.ensureNotMuted(userId);
        User recipient = conversation.getUserOne().getId().equals(userId) ? conversation.getUserTwo() : conversation.getUserOne();
        messagePolicy.require(userId, recipient);
        User sender = userRepository.getReferenceById(userId);
        DirectMessage message = new DirectMessage(sender, requireText(content), conversation);
        if (replyToId != null) {
            message.setReplyTo(messageRepository.findActive(replyToId, conversationId)
                    .orElseThrow(() -> new BadRequestException("The message you are replying to does not exist in this conversation")));
        }
        message = messageRepository.save(message);
        events.publishEvent(new LiveEvents.ConversationChanged(conversationId));
        return toResponse(message, Map.of(), sender);
    }

    /** The caller has now seen everything in the conversation. Opening it is what marks it, not the server's polling. */
    @Transactional
    public void markRead(Long userId, Long conversationId) {
        conversationAccess.require(userId, conversationId).markRead(userId, Instant.now());
        events.publishEvent(LiveEvents.UsersNotified.of(userId));
    }

    /** Newest first; same cursor rules as room messages. */
    @Transactional(readOnly = true)
    public CursorPage<DirectMessageResponse> list(Long userId, Long conversationId, Long before, int size) {
        conversationAccess.require(userId, conversationId);
        PageRequest limit = PageRequest.of(0, size + 1);
        List<DirectMessage> found = before == null
                ? messageRepository.findLatest(conversationId, limit)
                : messageRepository.findBefore(conversationId, before, limit);

        boolean hasMore = found.size() > size;
        List<DirectMessage> page = hasMore ? found.subList(0, size) : found;
        Map<Long, List<ReactionCount>> reactions = reactionService.summaries(
                page.stream().map(DirectMessage::getId).toList(), userId);
        List<DirectMessageResponse> content = page.stream().map(m -> toResponse(m, reactions, m.getSender())).toList();
        return new CursorPage<>(content, hasMore, hasMore ? page.get(page.size() - 1).getId() : null);
    }

    @Transactional
    public DirectMessageResponse edit(Long userId, Long conversationId, Long messageId, String content) {
        conversationAccess.require(userId, conversationId);
        DirectMessage message = find(conversationId, messageId);
        if (!message.getSender().getId().equals(userId)) {
            throw new ForbiddenException("You can only edit your own messages");
        }
        muteGuard.ensureNotMuted(userId);
        message.setContent(requireText(content));
        message.setEditedAt(Instant.now());
        events.publishEvent(new LiveEvents.ConversationChanged(conversationId));
        return toResponse(message, reactionService.summaries(List.of(messageId), userId), message.getSender());
    }

    /** Only the author can delete a private message. */
    @Transactional
    public void delete(Long userId, Long conversationId, Long messageId) {
        conversationAccess.require(userId, conversationId);
        DirectMessage message = find(conversationId, messageId);
        if (!message.getSender().getId().equals(userId)) {
            throw new ForbiddenException("You can only delete your own messages");
        }
        message.setDeleted(true);
        events.publishEvent(new LiveEvents.ConversationChanged(conversationId));
    }

    private DirectMessage find(Long conversationId, Long messageId) {
        return messageRepository.findActive(messageId, conversationId)
                .orElseThrow(() -> new NotFoundException("Message not found"));
    }

    private String requireText(String content) {
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) {
            throw new BadRequestException("Message must not be blank");
        }
        return text;
    }

    private DirectMessageResponse toResponse(DirectMessage message, Map<Long, List<ReactionCount>> reactions, User sender) {
        return new DirectMessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getContent(),
                message.getCreatedAt(),
                message.getEditedAt(),
                UserSummary.from(sender),
                reactions.getOrDefault(message.getId(), List.of()),
                ReplyPreview.of(message.getReplyTo()));
    }
}
