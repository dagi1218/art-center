package com.artcenter.communication.api;

import jakarta.validation.constraints.NotBlank;

public record SendMessageRequest(
        @NotBlank(message = "Message content cannot be empty.")
        String content
) {
}
