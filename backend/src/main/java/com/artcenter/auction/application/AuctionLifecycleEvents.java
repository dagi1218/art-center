package com.artcenter.auction.application;

import com.artcenter.communication.application.LifecycleNotificationType;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import com.artcenter.common.config.CorrelationIdFilter;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

final class AuctionLifecycleEvents {

    private AuctionLifecycleEvents() {
    }

    static void publish(
            ApplicationEventPublisher publisher,
            UUID auctionId,
            LifecycleNotificationType type,
            String eventKey,
            UUID recipientId,
            Long leadTimeSeconds
    ) {
        if (publisher == null) {
            return;
        }
        UUID eventId = UUID.nameUUIDFromBytes(
                (auctionId + ":" + type.name() + ":" + eventKey).getBytes(StandardCharsets.UTF_8));
        publisher.publishEvent(new AuctionLifecycleEvent(
                eventId,
                auctionId,
                type,
                Instant.now(),
                MDC.get(CorrelationIdFilter.MDC_KEY),
                recipientId,
                leadTimeSeconds
        ));
    }
}
