package com.artcenter.communication.blocking.dto;

import java.time.Instant;
import java.util.UUID;

public record BlockedUserResponse(
        UUID userId,
        Instant blockedAt
) {
}