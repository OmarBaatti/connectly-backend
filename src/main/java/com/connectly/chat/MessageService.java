package com.connectly.chat;

import com.connectly.live.LiveEvents;
import org.springframework.context.ApplicationEventPublisher;
import com.connectly.common.BadRequestException;
import com.connectly.common.CursorPage;
import com.connectly.common.ForbiddenException;
import com.connectly.common.NotFoundException;
import com.connectly.moderation.MuteGuard;
import com.connectly.security.AuthenticatedUser;
import com.connectly.user.Role;
import com.connectly.user.User;
import com.connectly.user.UserLocation;
import com.connectly.user.UserLocationRepository;
import com.connectly.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MessageService {

    private final ChatRoomRepository roomRepository;
    private final RoomMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final UserLocationRepository locationRepository;
    private final MuteGuard muteGuard;
    private final ReactionService reactionService;
    private final ApplicationEventPublisher events;

    public MessageResponse post(Long userId, Long roomId, String content) {
        return post(userId, roomId, content, null);
    }

    /** Posts a message, optionally as the answer to another message of the same room. */
    @Transactional
    public MessageResponse post(Long userId, Long roomId, String content, Long replyToId) {
        ChatRoom room = findRoom(roomId);
        User user = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
        muteGuard.ensureNotMuted(userId);
        RoomMessage message = new RoomMessage(user, requireText(content), room);
        if (replyToId != null) {
            message.setReplyTo(messageRepository.findActive(replyToId, roomId)
                    .orElseThrow(() -> new BadRequestException("The message you are replying to does not exist in this chat")));
        }
        message = messageRepository.save(message);
        events.publishEvent(new LiveEvents.RoomChanged(roomId));
        return toResponse(message, RoomContext.of(room), authorContexts(Set.of(userId)), Map.of());
    }

    /** Newest first. {@code before} is the id of the oldest message already shown, or null. */
    @Transactional(readOnly = true)
    public CursorPage<MessageResponse> list(Long viewerId, Long roomId, Long before, int size) {
        ChatRoom room = findRoom(roomId);
        PageRequest limit = PageRequest.of(0, size + 1);
        List<RoomMessage> found = before == null
                ? messageRepository.findLatest(roomId, limit)
                : messageRepository.findBefore(roomId, before, limit);

        boolean hasMore = found.size() > size;
        List<RoomMessage> page = hasMore ? found.subList(0, size) : found;
        Map<Long, AuthorContext> authors = authorContexts(
                page.stream().map(m -> m.getSender().getId()).collect(Collectors.toSet()));
        Map<Long, List<ReactionCount>> reactions = reactionService.summaries(
                page.stream().map(RoomMessage::getId).toList(), viewerId);
        RoomContext context = RoomContext.of(room);
        List<MessageResponse> content = page.stream().map(m -> toResponse(m, context, authors, reactions)).toList();
        Long nextBefore = hasMore ? page.get(page.size() - 1).getId() : null;
        return new CursorPage<>(content, hasMore, nextBefore);
    }

    @Transactional
    public MessageResponse edit(Long userId, Long roomId, Long messageId, String content) {
        ChatRoom room = findRoom(roomId);
        RoomMessage message = findMessage(roomId, messageId);
        if (!message.getSender().getId().equals(userId)) {
            throw new ForbiddenException("You can only edit your own messages");
        }
        muteGuard.ensureNotMuted(userId);
        message.setContent(requireText(content));
        message.setEditedAt(Instant.now());
        events.publishEvent(new LiveEvents.RoomChanged(roomId));
        return toResponse(message, RoomContext.of(room), authorContexts(Set.of(userId)),
                reactionService.summaries(List.of(messageId), userId));
    }

    /** Authors can delete their own messages; moderators and admins can delete anyone's. */
    @Transactional
    public void delete(AuthenticatedUser actor, Long roomId, Long messageId) {
        findRoom(roomId);
        RoomMessage message = findMessage(roomId, messageId);
        boolean isAuthor = message.getSender().getId().equals(actor.id());
        boolean isStaff = actor.role() == Role.MODERATOR || actor.role() == Role.ADMIN;
        if (!isAuthor && !isStaff) {
            throw new ForbiddenException("You can only delete your own messages");
        }
        message.setDeleted(true);
        events.publishEvent(new LiveEvents.RoomChanged(roomId));
    }

    private ChatRoom findRoom(Long roomId) {
        return roomRepository.findById(roomId).orElseThrow(() -> new NotFoundException("Room not found"));
    }

    private RoomMessage findMessage(Long roomId, Long messageId) {
        return messageRepository.findActive(messageId, roomId)
                .orElseThrow(() -> new NotFoundException("Message not found"));
    }

    private String requireText(String content) {
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) {
            throw new BadRequestException("Message must not be blank");
        }
        return text;
    }

    private Map<Long, AuthorContext> authorContexts(Set<Long> userIds) {
        Map<Long, AuthorContext> result = new HashMap<>();
        for (UserLocation location : locationRepository.findAllWithPlaceByUserIds(userIds)) {
            result.put(location.getUser().getId(), AuthorContext.of(location));
        }
        return result;
    }

    private MessageResponse toResponse(RoomMessage message, RoomContext room, Map<Long, AuthorContext> authors,
                                       Map<Long, List<ReactionCount>> reactions) {
        User sender = message.getSender();
        AuthorContext author = authors.getOrDefault(sender.getId(), AuthorContext.UNKNOWN);
        return new MessageResponse(
                message.getId(),
                message.getRoom().getId(),
                message.getContent(),
                message.getCreatedAt(),
                message.getEditedAt(),
                new AuthorResponse(sender.getId(), sender.getUsername(), sender.getProfileImageUrl(),
                        BadgeCalculator.badgeFor(room, author)),
                reactions.getOrDefault(message.getId(), List.of()),
                ReplyPreview.of(message.getReplyTo()));
    }
}
