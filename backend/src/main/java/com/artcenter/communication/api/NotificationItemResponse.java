package com.artcenter.communication.api;

import com.artcenter.communication.domain.Notification;

import java.time.Instant;
import java.util.UUID;

/**
 * Response representation of an inbox notification item (ART-95, FR-NOT-004).
 */
public record NotificationItemResponse(
        UUID id,
        String category,
        String title,
        String body,
        boolean read,
        boolean archived,
        String sourceEventType,
        String sourceEventId,
        Instant readAt,
        Instant createdAt
) {
    public static NotificationItemResponse from(Notification notification) {
        return new NotificationItemResponse(
                notification.getId(),
                notification.getCategory().name(),
                notification.getTitle(),
                notification.getBody(),
                notification.isRead(),
                notification.isArchived(),
                notification.getSourceEventType(),
                notification.getSourceEventId(),
                notification.getReadAt(),
                notification.getCreatedAt()
        );
    }
}
