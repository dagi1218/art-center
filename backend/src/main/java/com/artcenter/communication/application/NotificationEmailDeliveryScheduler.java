package com.artcenter.communication.application;

import com.artcenter.communication.infrastructure.NotificationEmailDeliveryRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@ConditionalOnProperty(
        name = "artcenter.notifications.email.scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class NotificationEmailDeliveryScheduler {

    private final NotificationEmailDeliveryRepository deliveryRepository;
    private final NotificationEmailDeliveryService deliveryService;

    public NotificationEmailDeliveryScheduler(
            NotificationEmailDeliveryRepository deliveryRepository,
            NotificationEmailDeliveryService deliveryService
    ) {
        this.deliveryRepository = deliveryRepository;
        this.deliveryService = deliveryService;
    }

    @Scheduled(fixedDelayString = "${artcenter.notifications.email.poll-interval-ms:30000}")
    public void dispatchDueEmails() {
        deliveryRepository.findDueIds(Instant.now(), PageRequest.of(0, 100))
                .forEach(deliveryService::process);
    }
}
