package com.connectly.ratelimit;

import org.springframework.http.HttpMethod;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.time.Duration;
import java.util.List;

/**
 * What is limited and how much. Anonymous endpoints (login, register) are limited per address
 * because there is no user yet; the others per user, falling back to the address when the
 * caller is not logged in. A request can match several rules (a specific one and the general one).
 */
final class RateLimitRules {

    enum Scope {
        ADDRESS,
        USER
    }

    record Rule(String name, HttpMethod method, PathPattern pattern, Scope scope, int limit, Duration window) {

        boolean matches(String httpMethod, org.springframework.http.server.PathContainer path) {
            return (method == null || method.name().equals(httpMethod)) && pattern.matches(path);
        }
    }

    private RateLimitRules() {
    }

    static List<Rule> defaults() {
        return List.of(
                // Stops password guessing and mass sign-ups.
                rule("login", HttpMethod.POST, "/api/auth/login", Scope.ADDRESS, 10, Duration.ofMinutes(1)),
                rule("register", HttpMethod.POST, "/api/auth/register", Scope.ADDRESS, 10, Duration.ofHours(1)),
                rule("refresh", HttpMethod.POST, "/api/auth/refresh", Scope.ADDRESS, 30, Duration.ofMinutes(1)),
                // Stops flooding chats.
                rule("room-message", HttpMethod.POST, "/api/rooms/*/messages", Scope.USER, 30, Duration.ofMinutes(1)),
                rule("direct-message", HttpMethod.POST, "/api/conversations/*/messages", Scope.USER, 30, Duration.ofMinutes(1)),
                rule("room-reaction", HttpMethod.PUT, "/api/rooms/*/messages/*/reactions", Scope.USER, 60, Duration.ofMinutes(1)),
                rule("direct-reaction", HttpMethod.PUT, "/api/conversations/*/messages/*/reactions", Scope.USER, 60, Duration.ofMinutes(1)),
                // Expensive or abusable actions.
                rule("report-room", HttpMethod.POST, "/api/rooms/*/messages/*/reports", Scope.USER, 10, Duration.ofHours(1)),
                rule("report-direct", HttpMethod.POST, "/api/conversations/*/messages/*/reports", Scope.USER, 10, Duration.ofHours(1)),
                rule("friend-request", HttpMethod.POST, "/api/friends/requests", Scope.USER, 30, Duration.ofHours(1)),
                rule("image-upload", HttpMethod.POST, "/api/users/me/profile-image", Scope.USER, 10, Duration.ofHours(1)),
                rule("location", HttpMethod.PUT, "/api/users/me/location", Scope.USER, 20, Duration.ofHours(1)),
                // GraphQL is one URL, so this caps its overall volume; chat mutations are also limited by name.
                rule("graphql", HttpMethod.POST, "/graphql", Scope.USER, 300, Duration.ofMinutes(1)),
                // Safety net for everything else.
                rule("api", null, "/api/**", Scope.USER, 600, Duration.ofMinutes(1)));
    }

    private static Rule rule(String name, HttpMethod method, String pattern, Scope scope, int limit, Duration window) {
        return new Rule(name, method, PathPatternParser.defaultInstance.parse(pattern), scope, limit, window);
    }
}
