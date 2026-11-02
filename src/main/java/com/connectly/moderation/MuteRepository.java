package com.connectly.moderation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MuteRepository extends JpaRepository<Mute, Long> {

    /** The mute that lasts longest, if the user is currently muted. */
    Optional<Mute> findFirstByUserIdAndExpiresAtAfterOrderByExpiresAtDesc(Long userId, Instant now);

    List<Mute> findByUserIdAndExpiresAtAfter(Long userId, Instant now);

    @EntityGraph(attributePaths = {"user", "mutedBy"})
    Page<Mute> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "mutedBy"})
    Page<Mute> findByExpiresAtAfterOrderByCreatedAtDescIdDesc(Instant now, Pageable pageable);
}
