
package com.artcenter.admin.application;

import com.artcenter.common.email.domain.EmailDeliveryAttempt;
import com.artcenter.common.email.infrastructure.EmailDeliveryAttemptRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class EmailDeliveryAdminServiceTest {

    private EmailDeliveryAttemptRepository repository;
    private CurrentUserPort currentUserPort;
    private AuthenticatedUserSummary currentUser;
    private EmailDeliveryAdminService service;

    @BeforeEach
    void setUp() {
        repository = mock(EmailDeliveryAttemptRepository.class);
        currentUserPort = mock(CurrentUserPort.class);
        currentUser = mock(AuthenticatedUserSummary.class);

        service = new EmailDeliveryAdminService(repository, currentUserPort);

        when(currentUserPort.requireCurrentUser()).thenReturn(currentUser);
    }

    @Test
    void adminCanRetrieveRecentEmailFailures() {
        when(currentUser.hasRole("ADMIN")).thenReturn(true);

        EmailDeliveryAttempt attempt = new EmailDeliveryAttempt(
                UUID.randomUUID(),
                "VERIFICATION",
                "smtp",
                false,
                "SMTP_DELIVERY_FAILED",
                "correlation-123",
                Instant.now()
        );

        when(repository.findTop100ByDeliveredFalseOrderByAttemptedAtDesc())
                .thenReturn(List.of(attempt));

        var failures = service.getRecentFailures();

        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).category()).isEqualTo("VERIFICATION");
        assertThat(failures.get(0).provider()).isEqualTo("smtp");
        assertThat(failures.get(0).failureCode())
                .isEqualTo("SMTP_DELIVERY_FAILED");
        assertThat(failures.get(0).correlationId())
                .isEqualTo("correlation-123");

        verify(repository).findTop100ByDeliveredFalseOrderByAttemptedAtDesc();
    }

    @Test
    void nonAdminCannotRetrieveEmailFailures() {
        when(currentUser.hasRole("ADMIN")).thenReturn(false);

        assertThatThrownBy(service::getRecentFailures)
                .isInstanceOf(DomainException.class)
                .hasMessage("Administrator access is required.");

        verify(repository, never())
                .findTop100ByDeliveredFalseOrderByAttemptedAtDesc();
    }
}
