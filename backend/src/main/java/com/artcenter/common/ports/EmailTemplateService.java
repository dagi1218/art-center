package com.artcenter.common.ports;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

/**
 * Renders standardized, HTML-escaped email messages for ART-1 identity verification
 * and ART-11 notification delivery (ART-107).
 */
@Service
public class EmailTemplateService {

    public EmailMessage buildEmailVerification(
            String recipientEmail,
            String recipientName,
            String verificationUrl,
            int expiresMinutes
    ) {
        String name = safeName(recipientName);
        String subject = "Verify your ArtCenter email address";
        String textBody = """
                Hello %s,

                Confirm your email address to activate your ArtCenter account:
                %s

                This link expires in %d minutes. If you did not create this account, ignore this email.
                """.formatted(name, verificationUrl, expiresMinutes);

        String htmlBody = """
                <div style="font-family:Inter,Arial,sans-serif;max-width:560px;margin:0 auto;padding:24px;">
                  <p style="font-size:12px;letter-spacing:0.14em;text-transform:uppercase;color:#a8552f;">ArtCenter</p>
                  <h2 style="font-size:24px;margin:8px 0;">Verify your email address</h2>
                  <p>Hello %s,</p>
                  <p>Confirm your email address to continue activating your ArtCenter account:</p>
                  <p><a href="%s" style="display:inline-block;padding:12px 20px;background:#111111;color:#ffffff;text-decoration:none;border-radius:999px;">Verify email</a></p>
                  <p style="font-size:13px;color:#555555;">This verification link expires in %d minutes.</p>
                </div>
                """.formatted(
                HtmlUtils.htmlEscape(name),
                HtmlUtils.htmlEscape(verificationUrl),
                expiresMinutes
        );

        return new EmailMessage(
                recipientEmail,
                subject,
                textBody,
                htmlBody,
                EmailDeliveryCategory.VERIFICATION
        );
    }

    public EmailMessage buildPasswordReset(
            String recipientEmail,
            String recipientName,
            String resetUrl,
            int expiresMinutes
    ) {
        String name = safeName(recipientName);
        String subject = "Reset your ArtCenter password";
        String textBody = """
                Hello %s,

                Use the link below to set a new password for your ArtCenter account:
                %s

                This link expires in %d minutes. If you did not request a reset, you can ignore this message.
                """.formatted(name, resetUrl, expiresMinutes);

        String htmlBody = """
                <div style="font-family:Inter,Arial,sans-serif;max-width:560px;margin:0 auto;padding:24px;">
                  <p style="font-size:12px;letter-spacing:0.14em;text-transform:uppercase;color:#a8552f;">ArtCenter Security</p>
                  <h2 style="font-size:24px;margin:8px 0;">Reset your password</h2>
                  <p>Hello %s,</p>
                  <p>Use the button below to choose a new password:</p>
                  <p><a href="%s" style="display:inline-block;padding:12px 20px;background:#111111;color:#ffffff;text-decoration:none;border-radius:999px;">Reset password</a></p>
                  <p style="font-size:13px;color:#555555;">This reset link expires in %d minutes.</p>
                </div>
                """.formatted(
                HtmlUtils.htmlEscape(name),
                HtmlUtils.htmlEscape(resetUrl),
                expiresMinutes
        );

        return new EmailMessage(
                recipientEmail,
                subject,
                textBody,
                htmlBody,
                EmailDeliveryCategory.PASSWORD_RESET
        );
    }

    public EmailMessage buildNotificationAlert(
            String recipientEmail,
            String categoryLabel,
            String title,
            String summary,
            String actionUrl
    ) {
        String safeCategory = (categoryLabel == null || categoryLabel.isBlank()) ? "UPDATE" : categoryLabel.trim();
        String safeTitle = (title == null || title.isBlank()) ? "ArtCenter notification" : title.trim();
        String safeSummary = (summary == null || summary.isBlank())
                ? "Sign in to your ArtCenter dashboard to review the latest activity."
                : summary.trim();
        String safeActionUrl = (actionUrl == null || actionUrl.isBlank()) ? "http://localhost:3000/dashboard" : actionUrl.trim();

        String subject = "[ArtCenter · " + safeCategory + "] " + safeTitle;
        String textBody = """
                %s

                %s

                Open ArtCenter: %s
                """.formatted(safeTitle, safeSummary, safeActionUrl);

        String htmlBody = """
                <div style="font-family:Inter,Arial,sans-serif;max-width:560px;margin:0 auto;padding:24px;">
                  <p style="font-size:12px;letter-spacing:0.14em;text-transform:uppercase;color:#a8552f;">ArtCenter · %s</p>
                  <h2 style="font-size:22px;margin:8px 0;">%s</h2>
                  <p>%s</p>
                  <p><a href="%s" style="display:inline-block;padding:10px 18px;background:#111111;color:#ffffff;text-decoration:none;border-radius:999px;">View in ArtCenter</a></p>
                </div>
                """.formatted(
                HtmlUtils.htmlEscape(safeCategory),
                HtmlUtils.htmlEscape(safeTitle),
                HtmlUtils.htmlEscape(safeSummary),
                HtmlUtils.htmlEscape(safeActionUrl)
        );

        return new EmailMessage(
                recipientEmail,
                subject,
                textBody,
                htmlBody,
                EmailDeliveryCategory.NOTIFICATION
        );
    }

    private String safeName(String recipientName) {
        return (recipientName == null || recipientName.isBlank()) ? "ArtCenter member" : recipientName.trim();
    }
}
