package com.artcenter.communication.application;

import com.artcenter.communication.domain.NotificationCategory;

import java.time.Instant;
import java.util.UUID;

/**
 * Reusable Spring domain event published by any module (transactions, auctions, exhibitions,
 * follows, moderation, security, messages) to emit persistent notifications (ART-92, FR-NOT-001).
 */
public record PlatformNotificationEvent(
        NotificationCategory category,
        UUID recipientId,
        String title,
        String body,
        String sourceEventType,
        String sourceEventId,
        Instant occurredAt
) {
}
