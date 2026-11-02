package com.connectly.chat;

import com.connectly.geo.Country;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The chat of one country (1:1 with {@link Country}). */
@Entity
@Table(name = "country_chat_rooms")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CountryChatRoom extends ChatRoom {

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "country_id", nullable = false, unique = true)
    private Country country;

    public CountryChatRoom(Country country) {
        super(country.getName());
        this.country = country;
    }
}
