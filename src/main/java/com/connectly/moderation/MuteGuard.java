package com.connectly.moderation;

import com.connectly.common.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** A mute silences a person everywhere: no posting, editing or reacting until it expires. */
@Component
@RequiredArgsConstructor
public class MuteGuard {

    private final MuteRepository muteRepository;

    public void ensureNotMuted(Long userId) {
        muteRepository.findFirstByUserIdAndExpiresAtAfterOrderByExpiresAtDesc(userId, Instant.now())
                .ifPresent(mute -> {
                    throw new ForbiddenException("You are muted until " + mute.getExpiresAt());
                });
    }
}
