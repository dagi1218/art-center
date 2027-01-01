package com.artcenter.admin.api;

import com.artcenter.common.storage.domain.StorageOperationAttempt;

import java.time.Instant;
import java.util.UUID;

public record StorageOperationFailureResponse(
        UUID id,
        String operation,
        String provider,
        String failureCode,
        String correlationId,
        Instant attemptedAt
) {
    public static StorageOperationFailureResponse from(
            StorageOperationAttempt attempt
    ) {
        return new StorageOperationFailureResponse(
                attempt.getId(),
                attempt.getOperation(),
                attempt.getProvider(),
                attempt.getFailureCode(),
                attempt.getCorrelationId(),
                attempt.getAttemptedAt()
        );
    }
}