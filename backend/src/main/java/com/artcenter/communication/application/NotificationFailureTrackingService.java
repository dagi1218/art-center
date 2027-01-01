package com.artcenter.communication.application;

import com.artcenter.common.config.CorrelationIdFilter;
import com.artcenter.communication.domain.NotificationGenerationFailure;
import com.artcenter.communication.infrastructure.NotificationGenerationFailureRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class NotificationFailureTrackingService {

    private static final Logger log =
            LoggerFactory.getLogger(NotificationFailureTrackingService.class);

    private final NotificationGenerationFailureRepository repository;

    public NotificationFailureTrackingService(
            NotificationGenerationFailureRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String eventType, RuntimeException exception) {

        String safeEventType = eventType == null || eventType.isBlank()
                ? "UNKNOWN"
                : eventType.substring(0, Math.min(eventType.length(), 80));

        String exceptionType = exception.getClass().getSimpleName();
        if (exceptionType.length() > 160) {
            exceptionType = exceptionType.substring(0, 160);
        }

        repository.save(new NotificationGenerationFailure(
                UUID.randomUUID(),
                safeEventType,
                exceptionType,
                MDC.get(CorrelationIdFilter.MDC_KEY),
                Instant.now()
        ));
    }
}