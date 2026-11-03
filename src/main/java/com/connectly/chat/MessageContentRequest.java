package com.connectly.chat;

import com.connectly.common.PlainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for posting and for editing a message. */
/**
 * {@code replyToId} (only when posting) is the message this one answers.
 */
public record MessageContentRequest(
        @NotBlank @Size(max = 2000) @PlainText(multiline = true) String content,
        @jakarta.validation.constraints.Min(1) Long replyToId) {

    public MessageContentRequest(String content) {
        this(content, null);
    }
}
