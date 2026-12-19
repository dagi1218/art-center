package com.artcenter.communication.application;

import com.artcenter.communication.domain.NotificationCategory;

import java.util.UUID;

/**
 * Command payload for generating a deduplicated persistent notification record (ART-92).
 */
public record GenerateNotificationCommand(
        UUID recipientId,
        NotificationCategory category,
        String title,
        String body,
        String sourceEventType,
        String sourceEventId
) {
}
