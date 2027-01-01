package com.artcenter.common.ports;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EmailTemplateServiceTest {

    private final EmailTemplateService templateService = new EmailTemplateService();

    @Test
    void rendersEscapedVerificationTemplateForArt1() {
        EmailMessage email = templateService.buildEmailVerification(
                "artist@example.com",
                "Selam <script>alert(1)</script>",
                "http://localhost:3000/verify?token=abc&x=1",
                30
        );

        assertThat(email.category()).isEqualTo(EmailDeliveryCategory.VERIFICATION);
        assertThat(email.to()).isEqualTo("artist@example.com");
        assertThat(email.textBody()).contains("http://localhost:3000/verify?token=abc&x=1");
        assertThat(email.htmlBody()).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(email.htmlBody()).doesNotContain("<script>");
    }

    @Test
    void rendersPasswordResetAndNotificationAlertTemplates() {
        EmailMessage reset = templateService.buildPasswordReset(
                "user@example.com",
                "Dawit",
                "http://localhost:3000/reset-password?token=xyz",
                15
        );
        assertThat(reset.category()).isEqualTo(EmailDeliveryCategory.PASSWORD_RESET);
        assertThat(reset.subject()).contains("Reset your ArtCenter password");

        EmailMessage alert = templateService.buildNotificationAlert(
                "collector@example.com",
                "AUCTIONS",
                "Outbid notice",
                "Another collector bid higher.",
                "http://localhost:3000/dashboard"
        );
        assertThat(alert.category()).isEqualTo(EmailDeliveryCategory.NOTIFICATION);
        assertThat(alert.subject()).isEqualTo("[ArtCenter · AUCTIONS] Outbid notice");
        assertThat(alert.htmlBody()).contains("View in ArtCenter");
    }
}
