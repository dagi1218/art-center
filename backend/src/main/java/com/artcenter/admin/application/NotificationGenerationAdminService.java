package com.artcenter.admin.application;

import com.artcenter.admin.api.NotificationGenerationFailureResponse;
import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.application.NotificationGenerationFailureQueryPort;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationGenerationAdminService {

    private final NotificationGenerationFailureQueryPort failureQueryPort;
    private final CurrentUserPort currentUserPort;

    public NotificationGenerationAdminService(
            NotificationGenerationFailureQueryPort failureQueryPort,
            CurrentUserPort currentUserPort
    ) {
        this.failureQueryPort = failureQueryPort;
        this.currentUserPort = currentUserPort;
    }

    @Transactional(readOnly = true)
    public List<NotificationGenerationFailureResponse> getRecentFailures() {
        var currentUser = currentUserPort.requireCurrentUser();

        if (!currentUser.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ADMIN_REQUIRED",
                    "Administrator access is required."
            );
        }

        return failureQueryPort.findTop100Recent()
                .stream()
                .map(NotificationGenerationFailureResponse::from)
                .toList();
    }
}