package com.artcenter.discovery.application;

import java.time.Instant;
import java.util.UUID;

public record ActivityFeedItem(
        String activityType,
        String actorAccountType,
        UUID actorAccountId,
        String actorDisplayName,
        String targetType,
        UUID targetId,
        String targetTitle,
        String targetImageUrl,
        Instant occurredAt
) {
}
