package com.connectly.moderation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface MuteRepository extends JpaRepository<Mute, Long> {

    /** The mute that lasts longest, if the user is currently muted. */
    Optional<Mute> findFirstByUserIdAndExpiresAtAfterOrderByExpiresAtDesc(Long userId, Instant now);
}
