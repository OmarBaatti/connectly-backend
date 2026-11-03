package com.connectly.auth;

import com.connectly.security.JwtProperties;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The refresh token travels only in a cookie that scripts cannot read ({@code HttpOnly}), is not sent
 * from other sites ({@code SameSite=Strict}) and is sent only to the auth endpoints ({@code Path}).
 * Without {@code Secure} it also works over plain HTTP, which local development needs.
 */
@Component
@RequiredArgsConstructor
public class RefreshCookie {

    public static final String NAME = "connectly_refresh";

    private final JwtProperties properties;

    public void attach(HttpServletResponse response, String token) {
        response.addHeader(HttpHeaders.SET_COOKIE, build(token, Duration.ofDays(properties.refreshDays())).toString());
    }

    public void clear(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, build("", Duration.ZERO).toString());
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(properties.refreshCookieSecure())
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(maxAge)
                .build();
    }
}
