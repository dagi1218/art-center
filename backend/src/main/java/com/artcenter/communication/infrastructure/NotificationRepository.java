package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.UUID;

public interface NotificationRepository
        extends JpaRepository<Notification, UUID>, JpaSpecificationExecutor<Notification> {

    boolean existsByRecipientIdAndSourceEventTypeAndSourceEventId(
            UUID recipientId,
            String sourceEventType,
            String sourceEventId
    );

    List<Notification> findAllByRecipientIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID recipientId);

    long countByRecipientIdAndDeletedAtIsNullAndArchivedFalseAndReadFalse(UUID recipientId);
}
