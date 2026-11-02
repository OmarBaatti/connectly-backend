package com.connectly.ratelimit;

import com.connectly.common.TooManyRequestsException;
import com.connectly.ratelimit.RateLimiter.Decision;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Applies a named per-user rule from {@link RateLimitRules} from code. The HTTP filter cannot
 * see inside a GraphQL request, so GraphQL mutations call this instead; it shares the filter's
 * counters, which makes a limit apply to REST and GraphQL together.
 */
@Component
@RequiredArgsConstructor
public class UserRateLimits {

    private final RateLimiter limiter;
    private final RateLimitProperties properties;
    private final List<RateLimitRules.Rule> rules = RateLimitRules.defaults();

    public void enforce(String ruleName, Long userId) {
        if (!properties.enabled()) {
            return;
        }
        RateLimitRules.Rule rule = rules.stream()
                .filter(r -> r.name().equals(ruleName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown rate limit rule " + ruleName));
        Decision decision = limiter.tryAcquire(rule.name() + "|user:" + userId, rule.limit(), rule.window());
        if (!decision.allowed()) {
            throw new TooManyRequestsException(
                    "Too many requests. Try again in " + decision.retryAfterSeconds() + " seconds.",
                    decision.retryAfterSeconds());
        }
    }
}
