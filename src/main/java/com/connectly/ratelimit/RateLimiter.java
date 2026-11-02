package com.connectly.ratelimit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * In-memory sliding-window limiter: each key remembers the times of its recent hits and is
 * refused once it has {@code limit} of them inside the window. Simple and dependency-free, but
 * the counters live in one process, so with several instances each would count separately
 * (a shared store such as Redis would be needed then).
 */
@Component
public class RateLimiter {

    public record Decision(boolean allowed, long retryAfterSeconds) {
        static final Decision ALLOWED = new Decision(true, 0);
    }

    private static final class Hits {
        final ArrayDeque<Long> times = new ArrayDeque<>();
        long windowMillis;
    }

    private final ConcurrentHashMap<String, Hits> keys = new ConcurrentHashMap<>();
    private final LongSupplier clock;

    @Autowired
    public RateLimiter() {
        this(System::currentTimeMillis);
    }

    RateLimiter(LongSupplier clock) {
        this.clock = clock;
    }

    /** Counts this hit if the key is under its limit; otherwise refuses it and says when to retry. */
    public Decision tryAcquire(String key, int limit, Duration window) {
        Hits hits = keys.computeIfAbsent(key, k -> new Hits());
        synchronized (hits) {
            long now = clock.getAsLong();
            hits.windowMillis = window.toMillis();
            prune(hits, now);
            if (hits.times.size() >= limit) {
                return refusal(hits, now);
            }
            hits.times.addLast(now);
            return Decision.ALLOWED;
        }
    }

    /** Says whether the key is over its limit without counting a hit. */
    public Decision peek(String key, int limit, Duration window) {
        Hits hits = keys.get(key);
        if (hits == null) {
            return Decision.ALLOWED;
        }
        synchronized (hits) {
            long now = clock.getAsLong();
            hits.windowMillis = window.toMillis();
            prune(hits, now);
            return hits.times.size() >= limit ? refusal(hits, now) : Decision.ALLOWED;
        }
    }

    /** Counts a hit no matter what (used for failed logins, which are only known afterwards). */
    public void record(String key, Duration window) {
        Hits hits = keys.computeIfAbsent(key, k -> new Hits());
        synchronized (hits) {
            long now = clock.getAsLong();
            hits.windowMillis = window.toMillis();
            prune(hits, now);
            hits.times.addLast(now);
        }
    }

    public void reset(String key) {
        keys.remove(key);
    }

    /** Drops keys whose hits have all expired, so memory does not grow with every client ever seen. */
    @Scheduled(fixedDelay = 5 * 60 * 1000L, initialDelay = 5 * 60 * 1000L)
    public void evictIdle() {
        long now = clock.getAsLong();
        keys.entrySet().removeIf(entry -> {
            Hits hits = entry.getValue();
            synchronized (hits) {
                prune(hits, now);
                return hits.times.isEmpty();
            }
        });
    }

    int trackedKeys() {
        return keys.size();
    }

    private void prune(Hits hits, long now) {
        long cutoff = now - hits.windowMillis;
        while (!hits.times.isEmpty() && hits.times.peekFirst() <= cutoff) {
            hits.times.removeFirst();
        }
    }

    private Decision refusal(Hits hits, long now) {
        long waitMillis = hits.times.peekFirst() + hits.windowMillis - now;
        return new Decision(false, Math.max(1, (waitMillis + 999) / 1000));
    }
}
