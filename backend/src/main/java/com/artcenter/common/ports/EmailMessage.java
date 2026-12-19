package com.artcenter.common.ports;

/**
 * Structured outbound email payload supporting plain-text and HTML templates (ART-107).
 */
public record EmailMessage(
        String to,
        String subject,
        String textBody,
        String htmlBody,
        EmailDeliveryCategory category
) {
    public static EmailMessage plain(String to, String subject, String textBody) {
        return new EmailMessage(to, subject, textBody, null, EmailDeliveryCategory.NOTIFICATION);
    }
}
