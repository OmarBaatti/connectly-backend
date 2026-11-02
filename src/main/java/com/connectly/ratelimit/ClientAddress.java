package com.connectly.ratelimit;

import jakarta.servlet.http.HttpServletRequest;

/** Works out which client a request came from, for per-address limits. */
public final class ClientAddress {

    private ClientAddress() {
    }

    /**
     * The socket address, or, only when told to trust the proxy in front of the app, the first
     * entry of X-Forwarded-For (the original client).
     */
    public static String of(HttpServletRequest request, boolean trustForwardHeaders) {
        if (trustForwardHeaders) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }
}
