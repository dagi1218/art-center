package com.artcenter.common.ports;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Offline/test email adapter logging masked recipient and subject metadata without
 * exposing verification tokens, links, or credentials (ART-107).
 */
@Component
@ConditionalOnProperty(name = "artcenter.mail.provider", havingValue = "console")
public class ConsoleEmailSenderAdapter implements EmailSenderPort {

    private static final Logger log = LoggerFactory.getLogger(ConsoleEmailSenderAdapter.class);
    private static final String PROVIDER = "console";

    @Override
    public EmailDeliveryResult deliver(EmailMessage message) {
        if (message == null
                || message.to() == null || message.to().isBlank()
                || message.subject() == null || message.subject().isBlank()
                || message.textBody() == null || message.textBody().isBlank()) {
            return EmailDeliveryResult.failure(
                    PROVIDER,
                    "INVALID_EMAIL_MESSAGE",
                    "Recipient address, subject, and text body are required."
            );
        }

        String category = message.category() == null
                ? EmailDeliveryCategory.NOTIFICATION.name()
                : message.category().name();

        log.info(
                "[CONSOLE EMAIL] category={} recipient={} subject=\"{}\"",
                category,
                SmtpEmailSenderAdapter.maskEmail(message.to()),
                message.subject().trim()
        );
        return EmailDeliveryResult.success(PROVIDER);
    }
}
