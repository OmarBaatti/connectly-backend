package com.connectly.graphql;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The GraphQL input type {@code PostMessageInput}, validated like the REST request body. */
public record PostMessageInput(
        @NotNull @Min(1) Long roomId,
        @NotBlank @Size(max = 2000) String content) {
}
