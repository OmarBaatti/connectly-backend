package com.connectly.auth;

import com.connectly.common.PlainText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 254) @PlainText String email,
        // Registration caps passwords at 72, so nothing longer can be right; this also keeps
        // absurdly long inputs away from BCrypt.
        @NotBlank @Size(max = 128) String password) {
}
