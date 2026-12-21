package com.artcenter.common.ports;

/**
 * Abstraction over external email delivery (ART-107: Mailpit locally, Brevo SMTP in demo/prod, console offline).
 */
public interface EmailSenderPort {

    EmailDeliveryResult deliver(EmailMessage message);

    default void send(String to, String subject, String body) {
        EmailDeliveryResult result = deliver(EmailMessage.plain(to, subject, body));
        if (result != null && !result.delivered()) {
            throw new IllegalStateException(
                    result.safeErrorMessage() != null ? result.safeErrorMessage() : "Email delivery failed."
            );
        }
    }
}
