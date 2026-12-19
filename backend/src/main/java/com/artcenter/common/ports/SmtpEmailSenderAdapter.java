package com.artcenter.common.ports;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/**
 * SMTP email adapter compatible with Mailpit (local Docker) and Brevo SMTP (ART-107).
 * Active when {@code artcenter.mail.provider=smtp} (default).
 */
@Component
@ConditionalOnProperty(name = "artcenter.mail.provider", havingValue = "smtp", matchIfMissing = true)
public class SmtpEmailSenderAdapter implements EmailSenderPort {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailSenderAdapter.class);
    private static final String PROVIDER = "smtp";

    private final JavaMailSender mailSender;
    private final EmailProperties emailProperties;

    public SmtpEmailSenderAdapter(JavaMailSender mailSender, EmailProperties emailProperties) {
        this.mailSender = mailSender;
        this.emailProperties = emailProperties;
    }

    @Override
    public EmailDeliveryResult deliver(EmailMessage message) {
        if (message == null
                || isBlank(message.to())
                || isBlank(message.subject())
                || isBlank(message.textBody())) {
            return EmailDeliveryResult.failure(
                    PROVIDER,
                    "INVALID_EMAIL_MESSAGE",
                    "Recipient address, subject, and text body are required."
            );
        }

        String fromAddress = emailProperties.getFromAddress();
        if (isBlank(fromAddress)) {
            return EmailDeliveryResult.failure(
                    PROVIDER,
                    "MISSING_SENDER_ADDRESS",
                    "Outbound sender email address is not configured."
            );
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            boolean hasHtml = !isBlank(message.htmlBody());
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage,
                    hasHtml,
                    StandardCharsets.UTF_8.name()
            );

            if (!isBlank(emailProperties.getFromName())) {
                helper.setFrom(fromAddress.trim(), emailProperties.getFromName().trim());
            } else {
                helper.setFrom(fromAddress.trim());
            }

            if (!isBlank(emailProperties.getReplyTo())) {
                helper.setReplyTo(emailProperties.getReplyTo().trim());
            }

            helper.setTo(message.to().trim());
            helper.setSubject(message.subject().trim());
            if (hasHtml) {
                helper.setText(message.textBody(), message.htmlBody());
            } else {
                helper.setText(message.textBody(), false);
            }

            mailSender.send(mimeMessage);
            return EmailDeliveryResult.success(PROVIDER);
        } catch (MailAuthenticationException ex) {
            log.error(
                    "SMTP authentication failure while sending {} email to {}",
                    safeCategory(message),
                    maskEmail(message.to())
            );
            return EmailDeliveryResult.failure(
                    PROVIDER,
                    "SMTP_AUTH_FAILED",
                    "Email provider authentication failed."
            );
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            log.error(
                    "SMTP delivery failed for {} email to {} ({})",
                    safeCategory(message),
                    maskEmail(message.to()),
                    ex.getClass().getSimpleName()
            );
            return EmailDeliveryResult.failure(
                    PROVIDER,
                    "SMTP_DELIVERY_FAILED",
                    "Email provider could not deliver the message."
            );
        }
    }

    private String safeCategory(EmailMessage message) {
        return message.category() == null ? EmailDeliveryCategory.NOTIFICATION.name() : message.category().name();
    }

    static String maskEmail(String email) {
        if (isBlank(email)) {
            return "***";
        }
        String trimmed = email.trim();
        int at = trimmed.indexOf('@');
        if (at <= 1) {
            return "***" + (at >= 0 ? trimmed.substring(at) : "");
        }
        return trimmed.charAt(0) + "***" + trimmed.substring(at);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
