package com.artcenter.communication.api;

import java.time.Instant;
import java.util.UUID;

public record BlockedUserResponse(
        UUID userId,
        Instant blockedAt
) {
}
