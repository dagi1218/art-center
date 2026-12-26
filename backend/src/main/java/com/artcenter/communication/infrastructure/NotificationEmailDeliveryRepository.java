package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.NotificationEmailDelivery;
import com.artcenter.communication.domain.NotificationEmailDeliveryStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationEmailDeliveryRepository
        extends JpaRepository<NotificationEmailDelivery, UUID> {

    Optional<NotificationEmailDelivery> findByNotificationId(UUID notificationId);

    List<NotificationEmailDelivery> findAllByStatusOrderByCreatedAtAsc(
            NotificationEmailDeliveryStatus status
    );

    @Query("""
            select delivery.id
            from NotificationEmailDelivery delivery
            where delivery.status = com.artcenter.communication.domain.NotificationEmailDeliveryStatus.PENDING
              and (delivery.nextAttemptAt is null or delivery.nextAttemptAt <= :now)
            order by delivery.createdAt asc
            """)
    List<UUID> findDueIds(@Param("now") Instant now, Pageable pageable);
}
