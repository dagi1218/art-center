
package com.artcenter.common.ports;

import com.artcenter.common.email.application.EmailDeliveryTrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ConsoleEmailSenderAdapterTest {

    private EmailDeliveryTrackingService trackingService;
    private ConsoleEmailSenderAdapter adapter;

    @BeforeEach
    void setUp() {
        trackingService = mock(EmailDeliveryTrackingService.class);
        adapter = new ConsoleEmailSenderAdapter(trackingService);
    }

    @Test
    void deliversValidEmailInConsoleMode() {
        EmailMessage message = new EmailMessage(
                "artist@example.com",
                "Verification notice",
                "Body",
                null,
                EmailDeliveryCategory.VERIFICATION
        );

        EmailDeliveryResult result = adapter.deliver(message);

        assertThat(result.delivered()).isTrue();
        assertThat(result.provider()).isEqualTo("console");

        verify(trackingService).record(
                message,
                EmailDeliveryResult.success("console")
        );
    }

    @Test
    void rejectsMissingRecipientOrBlankSubject() {
        EmailMessage message = new EmailMessage(
                "",
                "Subject",
                "Body",
                null,
                EmailDeliveryCategory.NOTIFICATION
        );

        EmailDeliveryResult result = adapter.deliver(message);

        assertThat(result.delivered()).isFalse();
        assertThat(result.failureCode()).isEqualTo("INVALID_EMAIL_MESSAGE");

        verify(trackingService).record(
                message,
                result
        );
    }

    @Test
    void deliveryShouldStillSucceedWhenTrackingFails() {
        EmailMessage message = new EmailMessage(
                "artist@example.com",
                "Verification notice",
                "Body",
                null,
                EmailDeliveryCategory.VERIFICATION
        );

        doThrow(new RuntimeException("Database unavailable"))
                .when(trackingService)
                .record(eq(message), any(EmailDeliveryResult.class));

        EmailDeliveryResult result = adapter.deliver(message);

        assertThat(result.delivered()).isTrue();
        assertThat(result.provider()).isEqualTo("console");
    }
}
