package com.connectly.user;

/** What a user lets others see of them besides their location (which has its own settings). */
public record PrivacyResponse(boolean listed, boolean showOnline) {

    public static PrivacyResponse from(User user) {
        return new PrivacyResponse(user.isListed(), user.isShowOnline());
    }
}
