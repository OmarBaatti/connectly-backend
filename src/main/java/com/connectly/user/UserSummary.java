package com.connectly.user;

/** The minimum needed to show a person in a list: who they are and their picture. */
public record UserSummary(Long id, String username, String profileImageUrl) {

    public static UserSummary from(User user) {
        return new UserSummary(user.getId(), user.getUsername(), user.getProfileImageUrl());
    }
}
