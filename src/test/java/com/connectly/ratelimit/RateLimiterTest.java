package com.connectly.ratelimit;

import com.connectly.ratelimit.RateLimiter.Decision;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

    private final AtomicLong now = new AtomicLong(1_000_000);
    private final RateLimiter limiter = new RateLimiter(now::get);
    private final Duration minute = Duration.ofMinutes(1);

    @Test
    void allowsUpToTheLimitThenRefusesAndSaysWhenToRetry() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("k", 3, minute).allowed()).isTrue();
            now.addAndGet(1_000);
        }

        Decision refused = limiter.tryAcquire("k", 3, minute);

        assertThat(refused.allowed()).isFalse();
        // The oldest hit was 3 s ago, so it frees up in 57 s.
        assertThat(refused.retryAfterSeconds()).isEqualTo(57);
    }

    @Test
    void theWindowSlidesSoOldHitsStopCounting() {
        limiter.tryAcquire("k", 2, minute);
        now.addAndGet(30_000);
        limiter.tryAcquire("k", 2, minute);
        assertThat(limiter.tryAcquire("k", 2, minute).allowed()).isFalse();

        now.addAndGet(30_001);   // the first hit is now older than a minute, the second is not

        assertThat(limiter.tryAcquire("k", 2, minute).allowed()).isTrue();
        assertThat(limiter.tryAcquire("k", 2, minute).allowed()).isFalse();
    }

    @Test
    void keysAreIndependent() {
        limiter.tryAcquire("a", 1, minute);

        assertThat(limiter.tryAcquire("a", 1, minute).allowed()).isFalse();
        assertThat(limiter.tryAcquire("b", 1, minute).allowed()).isTrue();
    }

    @Test
    void refusedHitsDoNotExtendTheBlock() {
        limiter.tryAcquire("k", 1, minute);
        for (int i = 0; i < 20; i++) {
            now.addAndGet(1_000);
            limiter.tryAcquire("k", 1, minute);
        }
        now.addAndGet(40_000);   // 60 s after the only counted hit

        assertThat(limiter.tryAcquire("k", 1, minute).allowed()).isTrue();
    }

    @Test
    void peekAndRecordSupportCountingFailuresAfterTheFact() {
        assertThat(limiter.peek("f", 2, minute).allowed()).isTrue();
        limiter.record("f", minute);
        assertThat(limiter.peek("f", 2, minute).allowed()).isTrue();
        limiter.record("f", minute);

        assertThat(limiter.peek("f", 2, minute).allowed()).isFalse();
        limiter.reset("f");
        assertThat(limiter.peek("f", 2, minute).allowed()).isTrue();
    }

    @Test
    void idleKeysAreEvicted() {
        limiter.tryAcquire("old", 5, minute);
        now.addAndGet(120_000);
        limiter.tryAcquire("fresh", 5, minute);

        limiter.evictIdle();

        assertThat(limiter.trackedKeys()).isEqualTo(1);
        assertThat(limiter.tryAcquire("fresh", 1, minute).allowed()).isFalse();
    }
}
