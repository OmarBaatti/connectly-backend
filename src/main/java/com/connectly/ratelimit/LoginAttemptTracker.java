package com.connectly.ratelimit;

import com.connectly.common.AuditLog;
import com.connectly.common.TooManyRequestsException;
import com.connectly.ratelimit.RateLimiter.Decision;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Brute-force protection per account: after {@value #MAX_FAILURES} wrong passwords for the same
 * email within 15 minutes, further attempts are refused (even with the right password) until
 * the oldest failure ages out. A successful login clears the count. The trade-off is that
 * someone can temporarily lock a known email by failing on purpose; that is accepted because
 * the alternative is unlimited guessing.
 */
@Component
@RequiredArgsConstructor
public class LoginAttemptTracker {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final RateLimiter limiter;
    private final RateLimitProperties properties;

    public void ensureNotBlocked(String email) {
        if (!properties.enabled()) {
            return;
        }
        Decision decision = limiter.peek(key(email), MAX_FAILURES, WINDOW);
        if (!decision.allowed()) {
            AuditLog.warn("LOGIN_LOCKED", "email", email, "retryAfterSeconds", decision.retryAfterSeconds());
            throw new TooManyRequestsException(
                    "Too many failed login attempts. Try again in " + decision.retryAfterSeconds() + " seconds.",
                    decision.retryAfterSeconds());
        }
    }

    public void recordFailure(String email) {
        if (properties.enabled()) {
            limiter.record(key(email), WINDOW);
        }
    }

    public void clear(String email) {
        limiter.reset(key(email));
    }

    private String key(String email) {
        return "login-fail|" + email;
    }
}
