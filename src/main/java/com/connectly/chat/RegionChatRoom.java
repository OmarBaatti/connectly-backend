package com.connectly.chat;

import com.connectly.geo.Region;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The chat of one region (1:1 with {@link Region}). */
@Entity
@Table(name = "region_chat_rooms")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RegionChatRoom extends ChatRoom {

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "region_id", nullable = false, unique = true)
    private Region region;

    public RegionChatRoom(Region region) {
        super(region.getName());
        this.region = region;
    }
}
