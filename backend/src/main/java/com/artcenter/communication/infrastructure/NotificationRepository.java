package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    boolean existsByRecipientIdAndSourceEventTypeAndSourceEventId(
            UUID recipientId,
            String sourceEventType,
            String sourceEventId
    );

    List<Notification> findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID recipientId);
}
