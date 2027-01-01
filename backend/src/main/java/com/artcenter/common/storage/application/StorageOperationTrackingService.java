package com.artcenter.common.storage.application;

import com.artcenter.common.config.CorrelationIdFilter;
import com.artcenter.common.storage.domain.StorageOperationAttempt;
import com.artcenter.common.storage.infrastructure.StorageOperationAttemptRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class StorageOperationTrackingService {

    private final StorageOperationAttemptRepository repository;

    public StorageOperationTrackingService(
            StorageOperationAttemptRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            String operation,
            boolean successful,
            String failureCode
    ) {
        repository.save(new StorageOperationAttempt(
                UUID.randomUUID(),
                operation,
                "cloudinary",
                successful,
                successful ? null : safeFailureCode(failureCode),
                MDC.get(CorrelationIdFilter.MDC_KEY),
                Instant.now()
        ));
    }

    private String safeFailureCode(String failureCode) {
        if (failureCode == null || failureCode.isBlank()) {
            return "STORAGE_OPERATION_FAILED";
        }

        return failureCode.substring(0, Math.min(failureCode.length(), 80));
    }
}