
package com.artcenter.common.ports;

import com.artcenter.common.email.application.EmailDeliveryTrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Offline/test email adapter that records delivery outcomes
 * without exposing message content or recipient details.
 */
@Component
@ConditionalOnProperty(
        name = "artcenter.mail.provider",
        havingValue = "console"
)
public class ConsoleEmailSenderAdapter implements EmailSenderPort {

    private static final Logger log =
            LoggerFactory.getLogger(ConsoleEmailSenderAdapter.class);

    private static final String PROVIDER = "console";

    private final EmailDeliveryTrackingService trackingService;

    @Autowired
    public ConsoleEmailSenderAdapter(
            EmailDeliveryTrackingService trackingService
    ) {
        this.trackingService = trackingService;
    }

    @Override
    public EmailDeliveryResult deliver(EmailMessage message) {

        if (message == null
                || message.to() == null || message.to().isBlank()
                || message.subject() == null || message.subject().isBlank()
                || message.textBody() == null || message.textBody().isBlank()) {

            return track(message, EmailDeliveryResult.failure(
                    PROVIDER,
                    "INVALID_EMAIL_MESSAGE",
                    "Recipient address, subject, and text body are required."
            ));
        }

        String category = message.category() == null
                ? EmailDeliveryCategory.NOTIFICATION.name()
                : message.category().name();

        log.info(
                "[CONSOLE EMAIL] category={} recipient={}",
                category,
                SmtpEmailSenderAdapter.maskEmail(message.to())
        );

        return track(message, EmailDeliveryResult.success(PROVIDER));
    }

    private EmailDeliveryResult track(
            EmailMessage message,
            EmailDeliveryResult result
    ) {
        try {
            trackingService.record(message, result);
        } catch (RuntimeException ex) {
            log.error(
                    "Could not persist email delivery outcome: category={}, exceptionType={}",
                    message == null || message.category() == null
                            ? EmailDeliveryCategory.NOTIFICATION.name()
                            : message.category().name(),
                    ex.getClass().getSimpleName()
            );
        }

        return result;
    }
}
