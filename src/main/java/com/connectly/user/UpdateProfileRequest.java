package com.connectly.user;

import com.connectly.common.PlainText;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Partial update: fields left out (null) are not changed. */
public record UpdateProfileRequest(
        @Pattern(regexp = "^[A-Za-z0-9_]{3,30}$",
                message = "must be 3-30 characters: letters, digits and underscore")
        String username,

        @Size(min = 1, max = 50) @PlainText String firstName,

        @Size(min = 1, max = 50) @PlainText String lastName) {
}
