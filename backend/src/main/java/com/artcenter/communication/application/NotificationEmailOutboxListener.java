package com.artcenter.communication.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class NotificationEmailOutboxListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEmailOutboxListener.class);

    private final NotificationEmailOutboxService outboxService;

    public NotificationEmailOutboxListener(NotificationEmailOutboxService outboxService) {
        this.outboxService = outboxService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        try {
            outboxService.enqueue(event);
        } catch (RuntimeException ex) {
            log.error(
                    "Notification email could not be queued: exceptionType={}",
                    ex.getClass().getSimpleName()
            );
        }
    }
}
