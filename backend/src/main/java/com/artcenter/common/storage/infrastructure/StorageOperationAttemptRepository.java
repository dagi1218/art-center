package com.artcenter.common.storage.infrastructure;

import com.artcenter.common.storage.domain.StorageOperationAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StorageOperationAttemptRepository
        extends JpaRepository<StorageOperationAttempt, UUID> {

    List<StorageOperationAttempt>
    findTop100BySuccessfulFalseOrderByAttemptedAtDesc();

    long countBySuccessfulFalse();
}