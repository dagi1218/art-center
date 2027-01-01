package com.artcenter.admin.api;

import com.artcenter.communication.domain.NotificationGenerationFailure;

import java.time.Instant;
import java.util.UUID;

public record NotificationGenerationFailureResponse(
        UUID id,
        String eventType,
        String exceptionType,
        String correlationId,
        Instant failedAt
) {
    public static NotificationGenerationFailureResponse from(
            NotificationGenerationFailure failure
    ) {
        return new NotificationGenerationFailureResponse(
                failure.getId(),
                failure.getEventType(),
                failure.getExceptionType(),
                failure.getCorrelationId(),
                failure.getFailedAt()
        );
    }
}