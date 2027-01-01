package com.artcenter.communication.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ConversationSummary(
        UUID id,
        List<UUID> participantIds,
        UUID artworkId,
        String lastMessagePreview,
        Instant lastMessageAt
) {
}
