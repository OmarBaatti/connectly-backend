package com.connectly.social;

import com.connectly.live.LiveEvents;
import org.springframework.context.ApplicationEventPublisher;
import com.connectly.common.BadRequestException;
import com.connectly.common.ConflictException;
import com.connectly.common.NotFoundException;
import com.connectly.common.PageResponse;
import com.connectly.social.FriendRequestResponse.Direction;
import com.connectly.user.User;
import com.connectly.user.UserRepository;
import com.connectly.user.UserSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class FriendService {

    private final FriendshipRepository friendshipRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;

    /**
     * Asks someone to be friends. If they had already asked the caller, both want it, so the
     * friendship is accepted straight away.
     */
    @Transactional
    public FriendRequestResponse sendRequest(Long userId, Long targetId) {
        if (userId.equals(targetId)) {
            throw new BadRequestException("You cannot send a friend request to yourself");
        }
        events.publishEvent(LiveEvents.UsersNotified.of(userId, targetId));
        User me = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
        User target = userRepository.findById(targetId).orElseThrow(() -> new NotFoundException("User not found"));

        var existing = friendshipRepository.findBetween(userId, targetId);
        if (existing.isPresent()) {
            Friendship friendship = existing.get();
            if (friendship.getStatus() == FriendshipStatus.ACCEPTED) {
                throw new ConflictException("You are already friends");
            }
            if (friendship.getRequester().getId().equals(userId)) {
                throw new ConflictException("You already sent a request to this user");
            }
            accept(friendship);
            return toResponse(friendship, userId);
        }
        return toResponse(friendshipRepository.save(new Friendship(me, target)), userId);
    }

    @Transactional
    public FriendRequestResponse accept(Long userId, Long requestId) {
        Friendship friendship = friendshipRepository.findById(requestId)
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING)
                .filter(f -> f.getAddressee().getId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Friend request not found"));
        accept(friendship);
        events.publishEvent(LiveEvents.UsersNotified.of(friendship.getRequester().getId(), friendship.getAddressee().getId()));
        return toResponse(friendship, userId);
    }

    /** The sender cancels or the recipient declines: either way the request disappears. */
    @Transactional
    public void cancelOrDecline(Long userId, Long requestId) {
        Friendship friendship = friendshipRepository.findById(requestId)
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING)
                .filter(f -> f.getRequester().getId().equals(userId) || f.getAddressee().getId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Friend request not found"));
        events.publishEvent(LiveEvents.UsersNotified.of(friendship.getRequester().getId(), friendship.getAddressee().getId()));
        friendshipRepository.delete(friendship);
    }

    @Transactional
    public void unfriend(Long userId, Long otherId) {
        Friendship friendship = friendshipRepository.findBetween(userId, otherId)
                .filter(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .orElseThrow(() -> new NotFoundException("You are not friends with this user"));
        events.publishEvent(LiveEvents.UsersNotified.of(userId, otherId));
        friendshipRepository.delete(friendship);
    }

    @Transactional(readOnly = true)
    public PageResponse<FriendResponse> friends(Long userId, int page, int size) {
        Page<Friendship> result = friendshipRepository.findFriends(userId, PageRequest.of(page, size));
        return PageResponse.of(
                result.getContent().stream()
                        .map(f -> new FriendResponse(UserSummary.from(other(f, userId)), f.getAcceptedAt()))
                        .toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PageResponse<FriendRequestResponse> requests(Long userId, Direction direction, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<Friendship> result = direction == Direction.INCOMING
                ? friendshipRepository.findIncoming(userId, pageable)
                : friendshipRepository.findOutgoing(userId, pageable);
        return PageResponse.of(
                result.getContent().stream().map(f -> toResponse(f, userId)).toList(),
                page, size, result.getTotalElements());
    }

    private void accept(Friendship friendship) {
        friendship.setStatus(FriendshipStatus.ACCEPTED);
        friendship.setAcceptedAt(Instant.now());
    }

    private User other(Friendship friendship, Long userId) {
        return friendship.getRequester().getId().equals(userId) ? friendship.getAddressee() : friendship.getRequester();
    }

    private FriendRequestResponse toResponse(Friendship friendship, Long userId) {
        boolean outgoing = friendship.getRequester().getId().equals(userId);
        return new FriendRequestResponse(
                friendship.getId(),
                UserSummary.from(other(friendship, userId)),
                friendship.getStatus(),
                outgoing ? Direction.OUTGOING : Direction.INCOMING,
                friendship.getCreatedAt());
    }
}
