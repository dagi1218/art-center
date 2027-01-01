
package com.artcenter.admin.application;

import com.artcenter.communication.domain.NotificationGenerationFailure;
import com.artcenter.communication.infrastructure.NotificationGenerationFailureRepository;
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

class NotificationGenerationAdminServiceTest {

    private NotificationGenerationFailureRepository repository;
    private CurrentUserPort currentUserPort;
    private AuthenticatedUserSummary currentUser;
    private NotificationGenerationAdminService service;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationGenerationFailureRepository.class);
        currentUserPort = mock(CurrentUserPort.class);
        currentUser = mock(AuthenticatedUserSummary.class);

        service = new NotificationGenerationAdminService(
                repository,
                currentUserPort
        );

        when(currentUserPort.requireCurrentUser()).thenReturn(currentUser);
    }

    @Test
    void adminCanRetrieveRecentNotificationFailures() {
        when(currentUser.hasRole("ADMIN")).thenReturn(true);

        NotificationGenerationFailure failure =
                new NotificationGenerationFailure(
                        UUID.randomUUID(),
                        "AUCTION_OUTBID",
                        "IllegalStateException",
                        "correlation-123",
                        Instant.now()
                );

        when(repository.findTop100ByOrderByFailedAtDesc())
                .thenReturn(List.of(failure));

        var failures = service.getRecentFailures();

        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).eventType())
                .isEqualTo("AUCTION_OUTBID");
        assertThat(failures.get(0).exceptionType())
                .isEqualTo("IllegalStateException");
        assertThat(failures.get(0).correlationId())
                .isEqualTo("correlation-123");

        verify(repository).findTop100ByOrderByFailedAtDesc();
    }

    @Test
    void nonAdminCannotRetrieveNotificationFailures() {
        when(currentUser.hasRole("ADMIN")).thenReturn(false);

        assertThatThrownBy(service::getRecentFailures)
                .isInstanceOf(DomainException.class)
                .hasMessage("Administrator access is required.");

        verify(repository, never()).findTop100ByOrderByFailedAtDesc();
    }
}
