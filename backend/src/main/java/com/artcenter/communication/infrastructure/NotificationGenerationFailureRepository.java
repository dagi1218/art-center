package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.NotificationGenerationFailure;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationGenerationFailureRepository
        extends JpaRepository<NotificationGenerationFailure, UUID> {

    List<NotificationGenerationFailure> findTop100ByOrderByFailedAtDesc();

    long countBy();
}