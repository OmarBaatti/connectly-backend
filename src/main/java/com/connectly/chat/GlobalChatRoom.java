package com.connectly.chat;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** The single room everybody can read and write in. */
@Entity
@Table(name = "global_chat_rooms")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GlobalChatRoom extends ChatRoom {

    public GlobalChatRoom(String name) {
        super(name);
    }
}
