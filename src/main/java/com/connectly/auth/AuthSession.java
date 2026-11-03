package com.connectly.auth;

/** What a login produces: the JSON for the client and the refresh token that goes into the cookie. */
public record AuthSession(AuthResponse response, String refreshToken) {
}
