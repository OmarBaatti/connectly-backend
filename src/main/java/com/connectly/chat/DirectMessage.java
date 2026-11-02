package com.connectly.chat;

import com.connectly.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "direct_messages", indexes = @Index(name = "idx_direct_messages_conversation", columnList = "conversation_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DirectMessage extends Message {

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    public DirectMessage(User sender, String content, Conversation conversation) {
        super(sender, content);
        this.conversation = conversation;
    }
}
