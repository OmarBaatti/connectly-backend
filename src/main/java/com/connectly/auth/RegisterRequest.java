package com.connectly.auth;

import com.connectly.common.PlainText;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 254)
        String email,

        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9_]{3,30}$",
                message = "must be 3-30 characters: letters, digits and underscore")
        String username,

        // BCrypt only uses the first 72 bytes, so longer passwords are rejected.
        @NotBlank
        @Size(min = 8, max = 72, message = "must be between 8 and 72 characters")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "must contain at least one letter and one digit")
        String password,

        @NotBlank @Size(max = 50) @PlainText
        String firstName,

        @NotBlank @Size(max = 50) @PlainText
        String lastName) {
}
