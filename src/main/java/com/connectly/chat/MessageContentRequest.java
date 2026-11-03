package com.connectly.chat;

import com.connectly.common.PlainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for posting and for editing a message. */
public record MessageContentRequest(
        @NotBlank @Size(max = 2000) @PlainText(multiline = true) String content) {
}
