package com.artcenter.communication.message.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MessageCreatedEvent(
        UUID messageId,
        UUID conversationId,
        UUID senderId,
        List<UUID> recipientIds,
        Instant createdAt
) {
}