package com.artcenter.common.ports;

/**
 * Abstraction over external email delivery (ART-107: Mailpit locally, Brevo SMTP in demo/prod, console offline).
 */
public interface EmailSenderPort {

    EmailDeliveryResult deliver(EmailMessage message);

    default void send(String to, String subject, String body) {
        deliver(EmailMessage.plain(to, subject, body));
    }
}
