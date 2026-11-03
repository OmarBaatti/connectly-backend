package com.connectly.presence;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Who is online: a user counts as online for two minutes after their last request. The app already talks to
 * the server every few seconds while it is open (chat and map refresh), so that is enough without a separate
 * heartbeat. Kept in memory like the rate limiter: nothing is written to the database for every request, a
 * restart simply starts with nobody online, and a second server would need a shared store.
 */
@Service
public class PresenceService {

    static final Duration WINDOW = Duration.ofMinutes(2);
    private static final int PRUNE_ABOVE = 10_000;

    private final Clock clock;
    private final ConcurrentHashMap<Long, Instant> lastSeen = new ConcurrentHashMap<>();

    @Autowired
    public PresenceService() {
        this(Clock.systemUTC());
    }

    PresenceService(Clock clock) {
        this.clock = clock;
    }

    /** Notes that this user just made a request. */
    public void touch(Long userId) {
        Instant now = clock.instant();
        lastSeen.put(userId, now);
        if (lastSeen.size() > PRUNE_ABOVE) {
            prune(now);
        }
    }

    public boolean isOnline(Long userId) {
        Instant seen = lastSeen.get(userId);
        return seen != null && seen.isAfter(clock.instant().minus(WINDOW));
    }

    /** Everyone seen in the last two minutes. */
    public Set<Long> onlineIds() {
        Instant cutoff = clock.instant().minus(WINDOW);
        return lastSeen.entrySet().stream()
                .filter(entry -> entry.getValue().isAfter(cutoff))
                .map(java.util.Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private void prune(Instant now) {
        Instant cutoff = now.minus(WINDOW);
        lastSeen.values().removeIf(seen -> !seen.isAfter(cutoff));
    }
}
