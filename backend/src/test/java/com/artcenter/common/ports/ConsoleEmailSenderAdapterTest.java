package com.artcenter.common.ports;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConsoleEmailSenderAdapterTest {

    private final ConsoleEmailSenderAdapter adapter = new ConsoleEmailSenderAdapter();

    @Test
    void deliversValidEmailInConsoleMode() {
        EmailDeliveryResult result = adapter.deliver(new EmailMessage(
                "artist@example.com",
                "Verification notice",
                "Body",
                null,
                EmailDeliveryCategory.VERIFICATION
        ));

        assertThat(result.delivered()).isTrue();
        assertThat(result.provider()).isEqualTo("console");
    }

    @Test
    void rejectsMissingRecipientOrBlankSubject() {
        EmailDeliveryResult result = adapter.deliver(new EmailMessage(
                "",
                "Subject",
                "Body",
                null,
                EmailDeliveryCategory.NOTIFICATION
        ));

        assertThat(result.delivered()).isFalse();
        assertThat(result.failureCode()).isEqualTo("INVALID_EMAIL_MESSAGE");
    }
}
