package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.NotificationEmailAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationEmailAttemptRepository
        extends JpaRepository<NotificationEmailAttempt, UUID> {

    List<NotificationEmailAttempt> findAllByDeliveryIdOrderByAttemptedAtAsc(UUID deliveryId);
}
