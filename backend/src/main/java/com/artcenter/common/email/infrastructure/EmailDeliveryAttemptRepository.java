package com.artcenter.common.email.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import com.artcenter.common.email.domain.EmailDeliveryAttempt;

import java.util.List;
import java.util.UUID;

public interface EmailDeliveryAttemptRepository
        extends JpaRepository<EmailDeliveryAttempt, UUID> {

    List<EmailDeliveryAttempt> findTop100ByDeliveredFalseOrderByAttemptedAtDesc();

    long countByDeliveredFalse();
}