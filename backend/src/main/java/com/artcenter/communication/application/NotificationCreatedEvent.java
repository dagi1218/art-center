package com.artcenter.communication.application;

import java.util.UUID;

public record NotificationCreatedEvent(UUID notificationId, UUID recipientId) {
}
