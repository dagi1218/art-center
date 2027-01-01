package com.artcenter.admin.application;

import com.artcenter.common.storage.domain.StorageOperationAttempt;
import com.artcenter.common.storage.infrastructure.StorageOperationAttemptRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StorageOperationAdminServiceTest {

    @Mock
    private StorageOperationAttemptRepository repository;

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private AuthenticatedUserSummary currentUser;

    @InjectMocks
    private StorageOperationAdminService adminService;

    @Test
    void adminCanRetrieveRecentStorageFailures() {
        StorageOperationAttempt failure = new StorageOperationAttempt(
                UUID.randomUUID(),
                "UPLOAD",
                "cloudinary",
                false,
                "UPLOAD_PROVIDER_FAILURE",
                "correlation-123",
                Instant.now()
        );

        when(currentUserPort.requireCurrentUser()).thenReturn(currentUser);
        when(currentUser.hasRole("ADMIN")).thenReturn(true);
        when(repository.findTop100BySuccessfulFalseOrderByAttemptedAtDesc())
                .thenReturn(List.of(failure));

        var result = adminService.getRecentFailures();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).operation()).isEqualTo("UPLOAD");
        assertThat(result.get(0).failureCode())
                .isEqualTo("UPLOAD_PROVIDER_FAILURE");

        verify(repository).findTop100BySuccessfulFalseOrderByAttemptedAtDesc();
    }

    @Test
    void nonAdminCannotRetrieveStorageFailures() {
        when(currentUserPort.requireCurrentUser()).thenReturn(currentUser);
        when(currentUser.hasRole("ADMIN")).thenReturn(false);

        assertThatThrownBy(() -> adminService.getRecentFailures())
                .isInstanceOf(DomainException.class);

        verifyNoInteractions(repository);
    }
}