package com.connectly.chat;

import com.connectly.geo.Country;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A chat about an interest category. Global when {@code country} is null; the column is there
 * so per-country interest chats can be added later without changing the model.
 */
@Entity
@Table(name = "interest_chat_rooms")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InterestChatRoom extends ChatRoom {

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "country_id")
    private Country country;

    public InterestChatRoom(Category category, Country country) {
        super(country == null ? category.getName() : category.getName() + " - " + country.getName());
        this.category = category;
        this.country = country;
    }
}
