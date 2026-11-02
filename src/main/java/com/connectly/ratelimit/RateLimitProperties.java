package com.connectly.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code trustForwardHeaders} must stay false unless the app runs behind a reverse proxy that
 * sets X-Forwarded-For itself; otherwise any client could pick its own address and dodge the limits.
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(boolean enabled, boolean trustForwardHeaders) {
}
