package com.artcenter.communication.infrastructure;

import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.communication.domain.NotificationPreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, UUID> {

    List<NotificationPreference> findAllByRecipientIdOrderByCategoryAsc(UUID recipientId);

    List<NotificationPreference> findAllByRecipientIdAndInAppEnabledFalse(UUID recipientId);

    Optional<NotificationPreference> findByRecipientIdAndCategory(
            UUID recipientId,
            NotificationCategory category
    );
}
