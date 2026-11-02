package com.connectly.user;

import java.time.Instant;

/** What the API exposes about a user: never the password hash or the real location. */
public record UserResponse(
        Long id,
        String email,
        String username,
        String firstName,
        String lastName,
        String profileImageUrl,
        Role role,
        Instant registeredAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                user.getFirstName(),
                user.getLastName(),
                user.getProfileImageUrl(),
                user.getRole(),
                user.getRegisteredAt());
    }
}
