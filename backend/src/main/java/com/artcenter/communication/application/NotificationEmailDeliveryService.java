package com.artcenter.communication.application;

import com.artcenter.common.ports.EmailDeliveryResult;
import com.artcenter.common.ports.EmailMessage;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.EmailTemplateService;
import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.domain.NotificationEmailAttempt;
import com.artcenter.communication.domain.NotificationEmailDelivery;
import com.artcenter.communication.domain.NotificationEmailDeliveryStatus;
import com.artcenter.communication.domain.NotificationPreference;
import com.artcenter.communication.infrastructure.NotificationEmailAttemptRepository;
import com.artcenter.communication.infrastructure.NotificationEmailDeliveryRepository;
import com.artcenter.communication.infrastructure.NotificationPreferenceRepository;
import com.artcenter.communication.infrastructure.NotificationRepository;
import com.artcenter.identity.application.NotificationRecipient;
import com.artcenter.identity.application.UserLookupPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
public class NotificationEmailDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(NotificationEmailDeliveryService.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final long MAX_RETRY_DELAY_MILLIS = 3_600_000L;
    private static final Set<String> RETRYABLE_FAILURE_CODES = Set.of(
            "SMTP_DELIVERY_FAILED",
            "SMTP_CONNECTION_FAILED",
            "EMAIL_PROVIDER_UNAVAILABLE",
            "EMAIL_PROVIDER_EXCEPTION"
    );

    private final NotificationEmailDeliveryRepository deliveryRepository;
    private final NotificationEmailAttemptRepository attemptRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final NotificationRepository notificationRepository;
    private final UserLookupPort userLookupPort;
    private final EmailSenderPort emailSender;
    private final EmailTemplateService emailTemplateService;
    private final String frontendBaseUrl;
    private final long retryDelayMillis;

    public NotificationEmailDeliveryService(
            NotificationEmailDeliveryRepository deliveryRepository,
            NotificationEmailAttemptRepository attemptRepository,
            NotificationPreferenceRepository preferenceRepository,
            NotificationRepository notificationRepository,
            UserLookupPort userLookupPort,
            EmailSenderPort emailSender,
            EmailTemplateService emailTemplateService,
            @Value("${artcenter.frontend.base-url:http://localhost:3000}") String frontendBaseUrl,
            @Value("${artcenter.notifications.email.retry-delay-ms:30000}") long retryDelayMillis
    ) {
        this.deliveryRepository = deliveryRepository;
        this.attemptRepository = attemptRepository;
        this.preferenceRepository = preferenceRepository;
        this.notificationRepository = notificationRepository;
        this.userLookupPort = userLookupPort;
        this.emailSender = emailSender;
        this.emailTemplateService = emailTemplateService;
        this.frontendBaseUrl = frontendBaseUrl;
        this.retryDelayMillis = retryDelayMillis;
    }

    @Transactional
    public void process(UUID deliveryId) {
        NotificationEmailDelivery delivery = deliveryRepository.findById(deliveryId).orElse(null);
        Instant now = Instant.now();
        if (delivery == null || !delivery.isDue(now)) {
            return;
        }

        Notification notification = notificationRepository.findById(delivery.getNotificationId())
                .orElse(null);
        NotificationRecipient recipient = userLookupPort.findNotificationRecipient(delivery.getRecipientId())
                .orElse(null);
        if (notification == null || recipient == null || !recipient.emailVerified()) {
            delivery.markSkipped(now);
            return;
        }

        NotificationPreference preference = preferenceRepository
                .findByRecipientIdAndCategory(delivery.getRecipientId(), notification.getCategory())
                .orElse(null);
        if (preference != null && !preference.isEmailEnabled() && !notification.isMandatory()) {
            delivery.markSkipped(now);
            return;
        }

        EmailMessage message = emailTemplateService.buildNotificationAlert(
                recipient.email(),
                notification.getCategory().name(),
                notification.getTitle(),
                notification.getBody(),
                frontendBaseUrl + "/dashboard"
        );

        EmailDeliveryResult result;
        try {
            result = emailSender.deliver(message);
        } catch (RuntimeException ex) {
            log.error(
                    "Notification email provider threw an exception: category={}, exceptionType={}",
                    notification.getCategory().name(),
                    ex.getClass().getSimpleName()
            );
            result = EmailDeliveryResult.failure(
                    "unknown",
                    "EMAIL_PROVIDER_EXCEPTION",
                    "Email provider could not deliver the message."
            );
        }
        if (result == null) {
            result = EmailDeliveryResult.failure(
                    "unknown",
                    "EMAIL_PROVIDER_EXCEPTION",
                    "Email provider did not return a delivery result."
            );
        }

        String failureCode = result.delivered()
                ? null
                : boundedFailureCode(result.failureCode());
        boolean retryable = failureCode != null && RETRYABLE_FAILURE_CODES.contains(failureCode);
        Instant retryAt = retryable
                ? now.plusMillis(retryDelayFor(delivery.getAttemptCount()))
                : null;

        if (result.delivered()) {
            delivery.recordSuccess(now);
        } else {
            delivery.recordFailure(failureCode, retryable, retryAt, MAX_ATTEMPTS, now);
        }

        attemptRepository.save(new NotificationEmailAttempt(
                delivery.getId(),
                boundedProvider(result.provider()),
                result.delivered(),
                retryable && delivery.getStatus() == NotificationEmailDeliveryStatus.PENDING,
                failureCode,
                now
        ));
    }

    private long retryDelayFor(int previousAttempts) {
        int multiplierPower = Math.min(previousAttempts, 10);
        long multiplier = 1L << multiplierPower;
        long baseDelay = Math.max(0, retryDelayMillis);
        if (baseDelay >= MAX_RETRY_DELAY_MILLIS / multiplier) {
            return MAX_RETRY_DELAY_MILLIS;
        }
        return baseDelay * multiplier;
    }

    private String boundedFailureCode(String failureCode) {
        if (failureCode == null || failureCode.isBlank()) {
            return "EMAIL_DELIVERY_FAILED";
        }
        String cleaned = failureCode.trim();
        return cleaned.length() > 80 ? cleaned.substring(0, 80) : cleaned;
    }

    private String boundedProvider(String provider) {
        if (provider == null || provider.isBlank()) {
            return "unknown";
        }
        String cleaned = provider.trim();
        return cleaned.length() > 32 ? cleaned.substring(0, 32) : cleaned;
    }
}
