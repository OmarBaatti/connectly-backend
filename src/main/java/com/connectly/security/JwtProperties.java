package com.connectly.security;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Bound from {@code app.jwt.*}. The app refuses to start with a missing or short secret.
 * The access token is short-lived; the refresh token lasts {@code refreshDays} and is revocable.
 */
@ConfigurationProperties(prefix = "app.jwt")
@Validated
public record JwtProperties(
        @NotBlank @Size(min = 32, message = "JWT secret must be at least 32 characters") String secret,
        long expirationMinutes,
        @DefaultValue("30") @Min(1) long refreshDays,
        @DefaultValue("false") boolean refreshCookieSecure) {
}
