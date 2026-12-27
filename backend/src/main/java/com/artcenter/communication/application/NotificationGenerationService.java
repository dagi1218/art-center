package com.artcenter.communication.application;

import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.infrastructure.NotificationRepository;
import com.artcenter.identity.application.UserLookupPort;
import org.springframework.context.ApplicationEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Generates recipient-scoped, deduplicated notification records inside an isolated
 * transaction so notification errors never corrupt originating operations (ART-92, FR-NOT-001).
 */
@Service
public class NotificationGenerationService implements NotificationGenerationPort {

    private static final Logger log = LoggerFactory.getLogger(NotificationGenerationService.class);
    private static final int MAX_TITLE_LENGTH = 160;
    private static final int MAX_BODY_LENGTH = 1000;
    private static final int MAX_EVENT_TYPE_LENGTH = 80;
    private static final int MAX_EVENT_ID_LENGTH = 128;

    private final NotificationRepository notificationRepository;
    private final UserLookupPort userLookupPort;
    private final ApplicationEventPublisher eventPublisher;

    public NotificationGenerationService(
            NotificationRepository notificationRepository,
            UserLookupPort userLookupPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.notificationRepository = notificationRepository;
        this.userLookupPort = userLookupPort;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UUID> generate(GenerateNotificationCommand command) {
        if (command == null || command.recipientId() == null || command.category() == null) {
            throw new IllegalArgumentException("Recipient ID and notification category are required.");
        }

        String title = sanitizeRequired(command.title(), "Notification title", MAX_TITLE_LENGTH);
        String sourceEventType = sanitizeRequired(command.sourceEventType(), "Source event type", MAX_EVENT_TYPE_LENGTH);
        String sourceEventId = sanitizeRequired(command.sourceEventId(), "Source event ID", MAX_EVENT_ID_LENGTH);
        String body = sanitizeOptional(command.body(), MAX_BODY_LENGTH);

        if (!userLookupPort.existsById(command.recipientId())) {
            log.debug("Skipping notification for non-persisted or unknown recipient.");
            return Optional.empty();
        }

        if (notificationRepository.existsByRecipientIdAndSourceEventTypeAndSourceEventId(
                command.recipientId(),
                sourceEventType,
                sourceEventId
        )) {
            return Optional.empty();
        }

        try {
            Notification saved = notificationRepository.saveAndFlush(new Notification(
                    UUID.randomUUID(),
                    command.recipientId(),
                    command.category(),
                    title,
                    body,
                    sourceEventType,
                    sourceEventId
            ));
            eventPublisher.publishEvent(new NotificationCreatedEvent(saved.getId(), saved.getRecipientId()));
            return Optional.of(saved.getId());
        } catch (DataIntegrityViolationException ex) {
            // Concurrent retry hit uq_notifications_recipient_source; treat as idempotent no-op.
            log.debug("Duplicate notification ignored: eventType={}", sourceEventType);
            return Optional.empty();
        }
    }

    private String sanitizeRequired(String raw, String fieldName, int maxLength) {
        String cleaned = cleanText(raw, maxLength);
        if (cleaned == null || cleaned.isEmpty()) {
            throw new IllegalArgumentException(fieldName + " is required.");
        }
        return cleaned;
    }

    private String sanitizeOptional(String raw, int maxLength) {
        return cleanText(raw, maxLength);
    }

    private String cleanText(String raw, int maxLength) {
        if (raw == null) {
            return null;
        }
        String collapsed = raw.replaceAll("[\\r\\n\\t]+", " ").trim();
        if (collapsed.isEmpty()) {
            return null;
        }
        return collapsed.length() > maxLength ? collapsed.substring(0, maxLength) : collapsed;
    }
}
