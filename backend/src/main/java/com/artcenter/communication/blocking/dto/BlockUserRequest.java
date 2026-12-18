package com.artcenter.communication.blocking.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record BlockUserRequest(

        @NotNull(message = "The user ID to block is required.")
        UUID userId

) {
}