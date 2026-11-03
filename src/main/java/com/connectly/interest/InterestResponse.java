package com.connectly.interest;

import com.connectly.chat.Category;

/** A subject someone is interested in, with the icon to show next to it. */
public record InterestResponse(Long id, String name, String emoji, String imageUrl) {

    public static InterestResponse from(Category category) {
        return new InterestResponse(category.getId(), category.getName(), category.getEmoji(), category.getImageUrl());
    }
}
