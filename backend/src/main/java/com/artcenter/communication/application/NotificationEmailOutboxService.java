package com.artcenter.communication.application;

import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.domain.NotificationEmailDelivery;
import com.artcenter.communication.domain.NotificationPreference;
import com.artcenter.communication.infrastructure.NotificationEmailDeliveryRepository;
import com.artcenter.communication.infrastructure.NotificationPreferenceRepository;
import com.artcenter.communication.infrastructure.NotificationRepository;
import com.artcenter.identity.application.NotificationRecipient;
import com.artcenter.identity.application.UserLookupPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationEmailOutboxService {

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final NotificationEmailDeliveryRepository deliveryRepository;
    private final UserLookupPort userLookupPort;

    public NotificationEmailOutboxService(
            NotificationRepository notificationRepository,
            NotificationPreferenceRepository preferenceRepository,
            NotificationEmailDeliveryRepository deliveryRepository,
            UserLookupPort userLookupPort
    ) {
        this.notificationRepository = notificationRepository;
        this.preferenceRepository = preferenceRepository;
        this.deliveryRepository = deliveryRepository;
        this.userLookupPort = userLookupPort;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enqueue(NotificationCreatedEvent event) {
        Notification notification = notificationRepository.findById(event.notificationId())
                .orElseThrow(() -> new IllegalStateException("Created notification was not found."));
        if (!notification.getRecipientId().equals(event.recipientId())) {
            throw new IllegalStateException("Notification recipient does not match the outbox event.");
        }

        NotificationPreference preference = preferenceRepository
                .findByRecipientIdAndCategory(event.recipientId(), notification.getCategory())
                .orElse(null);
        if (preference != null && !preference.isEmailEnabled() && !notification.isMandatory()) {
            return;
        }

        NotificationRecipient recipient = userLookupPort.findNotificationRecipient(event.recipientId())
                .orElse(null);
        if (recipient == null || !recipient.emailVerified()) {
            return;
        }

        deliveryRepository.save(new NotificationEmailDelivery(
                notification.getId(),
                notification.getRecipientId()
        ));
    }
}
