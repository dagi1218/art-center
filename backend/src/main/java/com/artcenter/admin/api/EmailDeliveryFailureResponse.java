package com.artcenter.admin.api;

import com.artcenter.common.email.domain.EmailDeliveryAttempt;

import java.time.Instant;
import java.util.UUID;

public record EmailDeliveryFailureResponse(
        UUID id,
        String category,
        String provider,
        String failureCode,
        String correlationId,
        Instant attemptedAt
) {
    public static EmailDeliveryFailureResponse from(EmailDeliveryAttempt attempt) {
        return new EmailDeliveryFailureResponse(
                attempt.getId(),
                attempt.getCategory(),
                attempt.getProvider(),
                attempt.getFailureCode(),
                attempt.getCorrelationId(),
                attempt.getAttemptedAt()
        );
    }
}