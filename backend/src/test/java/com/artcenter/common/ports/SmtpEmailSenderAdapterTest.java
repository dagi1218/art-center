package com.artcenter.common.ports;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SmtpEmailSenderAdapterTest {

    @Mock
    private JavaMailSender mailSender;

    private SmtpEmailSenderAdapter adapter;

    @BeforeEach
    void setUp() {
        EmailProperties properties = new EmailProperties(
                "smtp",
                "no-reply@artcenter.test",
                "ArtCenter",
                "support@artcenter.test"
        );
        adapter = new SmtpEmailSenderAdapter(mailSender, properties);
    }

    @Test
    void deliversMultipartEmailWithConfiguredFromAndReplyTo() throws Exception {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        EmailDeliveryResult result = adapter.deliver(new EmailMessage(
                "collector@example.com",
                "Verify account",
                "Confirm via link",
                "<p>Confirm via link</p>",
                EmailDeliveryCategory.VERIFICATION
        ));

        assertThat(result.delivered()).isTrue();
        assertThat(result.provider()).isEqualTo("smtp");
        assertThat(mimeMessage.getFrom()[0].toString()).contains("no-reply@artcenter.test");
        assertThat(mimeMessage.getReplyTo()[0].toString()).contains("support@artcenter.test");
        assertThat(mimeMessage.getSubject()).isEqualTo("Verify account");
        verify(mailSender).send(mimeMessage);
    }

    @Test
    void returnsSanitizedFailureOnAuthenticationErrorWithoutLeakingSecrets() {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MailAuthenticationException("535 Invalid credentials super-secret-key"))
                .when(mailSender).send(any(MimeMessage.class));

        EmailDeliveryResult result = adapter.deliver(
                EmailMessage.plain("user@example.com", "Alert", "Body")
        );

        assertThat(result.delivered()).isFalse();
        assertThat(result.failureCode()).isEqualTo("SMTP_AUTH_FAILED");
        assertThat(result.safeErrorMessage()).doesNotContain("super-secret-key");
    }

    @Test
    void returnsSanitizedFailureOnRelayOutage() {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MailSendException("Connection refused to smtp-relay.brevo.com"))
                .when(mailSender).send(any(MimeMessage.class));

        EmailDeliveryResult result = adapter.deliver(
                EmailMessage.plain("user@example.com", "Alert", "Body")
        );

        assertThat(result.delivered()).isFalse();
        assertThat(result.failureCode()).isEqualTo("SMTP_DELIVERY_FAILED");
    }

    @Test
    void masksEmailSafely() {
        assertThat(SmtpEmailSenderAdapter.maskEmail("selamawit@example.com"))
                .isEqualTo("s***@example.com");
        assertThat(SmtpEmailSenderAdapter.maskEmail("a@example.com"))
                .isEqualTo("***@example.com");
    }
}
