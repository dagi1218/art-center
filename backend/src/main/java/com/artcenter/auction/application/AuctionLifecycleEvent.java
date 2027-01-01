package com.artcenter.auction.application;

import com.artcenter.communication.application.LifecycleNotificationType;

import java.time.Instant;
import java.util.UUID;

public record AuctionLifecycleEvent(
        UUID eventId,
        UUID auctionId,
        LifecycleNotificationType type,
        Instant occurredAt,
        String correlationId,
        UUID recipientId,
        Long leadTimeSeconds
) {
}
