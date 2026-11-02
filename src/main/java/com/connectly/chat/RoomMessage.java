package com.connectly.chat;

import com.connectly.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "room_messages", indexes = @Index(name = "idx_room_messages_room", columnList = "room_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoomMessage extends Message {

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private ChatRoom room;

    public RoomMessage(User sender, String content, ChatRoom room) {
        super(sender, content);
        this.room = room;
    }
}
