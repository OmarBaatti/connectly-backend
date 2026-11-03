package com.connectly.notification;

import com.connectly.moderation.MuteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repository;
    private final MuteRepository mutes;

    @Transactional(readOnly = true)
    public NotificationSummary summary(Long userId) {
        Instant mutedUntil = mutes.findFirstByUserIdAndExpiresAtAfterOrderByExpiresAtDesc(userId, Instant.now())
                .map(mute -> mute.getExpiresAt())
                .orElse(null);
        return new NotificationSummary(
                repository.unreadMessages(userId),
                repository.unreadConversations(userId),
                repository.incomingFriendRequests(userId),
                mutedUntil);
    }
}
