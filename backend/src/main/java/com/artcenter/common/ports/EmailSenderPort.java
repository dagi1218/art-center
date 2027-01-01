package com.artcenter.common.ports;

/**
 * Abstraction over external email delivery (ART-107: Mailpit locally, Brevo SMTP in demo/prod, console offline).
 */
public interface EmailSenderPort {

    EmailDeliveryResult deliver(EmailMessage message);

    default void send(
            String to,
            String subject,
            String body,
            EmailDeliveryCategory category
    ) {
        EmailDeliveryResult result = deliver(
                new EmailMessage(to, subject, body, null, category)
        );

        if (result == null || !result.delivered()) {
            throw new IllegalStateException(
                    result != null && result.safeErrorMessage() != null
                            ? result.safeErrorMessage()
                            : "Email delivery failed."
            );
        }
    }

    default void send(String to, String subject, String body) {
        send(to, subject, body, EmailDeliveryCategory.NOTIFICATION);
    }
}
