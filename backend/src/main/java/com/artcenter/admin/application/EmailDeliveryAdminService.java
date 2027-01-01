package com.artcenter.admin.application;

import com.artcenter.admin.api.EmailDeliveryFailureResponse;
import com.artcenter.common.email.infrastructure.EmailDeliveryAttemptRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class EmailDeliveryAdminService {

    private final EmailDeliveryAttemptRepository repository;
    private final CurrentUserPort currentUserPort;

    public EmailDeliveryAdminService(
            EmailDeliveryAttemptRepository repository,
            CurrentUserPort currentUserPort
    ) {
        this.repository = repository;
        this.currentUserPort = currentUserPort;
    }

    @Transactional(readOnly = true)
    public List<EmailDeliveryFailureResponse> getRecentFailures() {

        var currentUser = currentUserPort.requireCurrentUser();

        if (!currentUser.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ADMIN_REQUIRED",
                    "Administrator access is required."
            );
        }

        return repository
                .findTop100ByDeliveredFalseOrderByAttemptedAtDesc()
                .stream()
                .map(EmailDeliveryFailureResponse::from)
                .toList();
    }
}