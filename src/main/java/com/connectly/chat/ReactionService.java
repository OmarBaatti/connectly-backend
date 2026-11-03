package com.connectly.chat;

import com.connectly.live.LiveEvents;
import org.springframework.context.ApplicationEventPublisher;
import com.connectly.common.BadRequestException;
import com.connectly.common.NotFoundException;
import com.connectly.moderation.MuteGuard;
import com.connectly.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reactions on room messages and on direct messages. Only a fixed set of emoji is accepted, so
 * clients get a predictable picker and nobody can use the field to store arbitrary text.
 */
@Service
@RequiredArgsConstructor
public class ReactionService {

    /** Allowed reactions, in display order. The variation selector (U+FE0F) is ignored when matching. */
    static final List<String> ALLOWED = List.of(
            "👍",         // thumbs up
            "👎",         // thumbs down
            "❤️",         // heart
            "😂",         // laughing
            "😮",         // surprised
            "😢",         // sad
            "🙏",         // thanks
            "🎉",         // party
            "🔥",         // fire
            "👏");        // clapping

    private final ReactionRepository reactionRepository;
    private final RoomMessageRepository roomMessageRepository;
    private final DirectMessageRepository directMessageRepository;
    private final ConversationAccess conversationAccess;
    private final UserRepository userRepository;
    private final MuteGuard muteGuard;
    private final ApplicationEventPublisher events;

    public List<String> allowed() {
        return ALLOWED;
    }

    @Transactional
    public List<ReactionCount> addToRoomMessage(Long userId, Long roomId, Long messageId, String emoji) {
        RoomMessage message = roomMessageRepository.findActive(messageId, roomId)
                .orElseThrow(() -> new NotFoundException("Message not found"));
        return add(userId, message, emoji);
    }

    @Transactional
    public List<ReactionCount> removeFromRoomMessage(Long userId, Long roomId, Long messageId, String emoji) {
        RoomMessage message = roomMessageRepository.findActive(messageId, roomId)
                .orElseThrow(() -> new NotFoundException("Message not found"));
        return remove(userId, message, emoji);
    }

    @Transactional
    public List<ReactionCount> addToDirectMessage(Long userId, Long conversationId, Long messageId, String emoji) {
        conversationAccess.require(userId, conversationId);
        DirectMessage message = directMessageRepository.findActive(messageId, conversationId)
                .orElseThrow(() -> new NotFoundException("Message not found"));
        return add(userId, message, emoji);
    }

    @Transactional
    public List<ReactionCount> removeFromDirectMessage(Long userId, Long conversationId, Long messageId, String emoji) {
        conversationAccess.require(userId, conversationId);
        DirectMessage message = directMessageRepository.findActive(messageId, conversationId)
                .orElseThrow(() -> new NotFoundException("Message not found"));
        return remove(userId, message, emoji);
    }

    /** Reactions of many messages at once, keyed by message id (messages without any are absent). */
    @Transactional(readOnly = true)
    public Map<Long, List<ReactionCount>> summaries(Collection<Long> messageIds, Long viewerId) {
        if (messageIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<ReactionCount>> result = new HashMap<>();
        for (ReactionRepository.ReactionRow row : reactionRepository.summarize(messageIds, viewerId)) {
            result.computeIfAbsent(row.getMessageId(), id -> new ArrayList<>())
                    .add(new ReactionCount(row.getEmoji(), row.getTotal(), row.getMine() > 0));
        }
        return result;
    }

    private List<ReactionCount> add(Long userId, Message message, String emoji) {
        String canonical = canonical(emoji);
        muteGuard.ensureNotMuted(userId);
        if (!reactionRepository.existsByMessageIdAndUserIdAndEmoji(message.getId(), userId, canonical)) {
            reactionRepository.save(new Reaction(message, userRepository.getReferenceById(userId), canonical));
        }
        announce(message);
        return summaries(java.util.Set.of(message.getId()), userId).getOrDefault(message.getId(), List.of());
    }

    private List<ReactionCount> remove(Long userId, Message message, String emoji) {
        reactionRepository.removeReaction(message.getId(), userId, canonical(emoji));
        announce(message);
        return summaries(java.util.Set.of(message.getId()), userId).getOrDefault(message.getId(), List.of());
    }

    /** Tells whoever is looking at the room or conversation that a reaction changed. */
    private void announce(Message message) {
        if (message instanceof RoomMessage roomMessage) {
            events.publishEvent(new LiveEvents.RoomChanged(roomMessage.getRoom().getId()));
        } else if (message instanceof DirectMessage directMessage) {
            events.publishEvent(new LiveEvents.ConversationChanged(directMessage.getConversation().getId()));
        }
    }

    private String canonical(String emoji) {
        if (emoji == null || emoji.isBlank()) {
            throw new BadRequestException("emoji is required");
        }
        String wanted = stripVariation(emoji.trim());
        Map<String, String> byBase = new LinkedHashMap<>();
        ALLOWED.forEach(allowed -> byBase.put(stripVariation(allowed), allowed));
        String match = byBase.get(wanted);
        if (match == null) {
            throw new BadRequestException("That reaction is not supported; see GET /api/reactions");
        }
        return match;
    }

    private String stripVariation(String text) {
        return text.replace("️", "");
    }
}
