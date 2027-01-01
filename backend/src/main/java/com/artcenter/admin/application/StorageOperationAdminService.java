package com.artcenter.admin.application;

import com.artcenter.admin.api.StorageOperationFailureResponse;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.storage.infrastructure.StorageOperationAttemptRepository;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class StorageOperationAdminService {

    private final StorageOperationAttemptRepository repository;
    private final CurrentUserPort currentUserPort;

    public StorageOperationAdminService(
            StorageOperationAttemptRepository repository,
            CurrentUserPort currentUserPort
    ) {
        this.repository = repository;
        this.currentUserPort = currentUserPort;
    }

    @Transactional(readOnly = true)
    public List<StorageOperationFailureResponse> getRecentFailures() {
        var currentUser = currentUserPort.requireCurrentUser();

        if (!currentUser.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ADMIN_REQUIRED",
                    "Administrator access is required."
            );
        }

        return repository
                .findTop100BySuccessfulFalseOrderByAttemptedAtDesc()
                .stream()
                .map(StorageOperationFailureResponse::from)
                .toList();
    }
}