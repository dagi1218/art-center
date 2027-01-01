package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Arrays;

/**
 * Reusable server-side authorization checks for ART-17. Only currently ACTIVE roles grant privileges.
 */
@Service
public class AuthorizationService {

    private final CurrentUserPort currentUserPort;

    public AuthorizationService(CurrentUserPort currentUserPort) {
        this.currentUserPort = currentUserPort;
    }

    public AuthenticatedUserSummary requireAuthenticatedUser() {
        return currentUserPort.requireCurrentUser();
    }

    public AuthenticatedUserSummary requireRole(String roleType) {
        AuthenticatedUserSummary user = requireAuthenticatedUser();
        if (!user.hasRole(roleType)) {
            throw forbidden();
        }
        return user;
    }

    public AuthenticatedUserSummary requireAnyRole(String... roleTypes) {
        AuthenticatedUserSummary user = requireAuthenticatedUser();
        boolean allowed = Arrays.stream(roleTypes).anyMatch(user::hasRole);
        if (!allowed) {
            throw forbidden();
        }
        return user;
    }

    private DomainException forbidden() {
        return new DomainException(
                HttpStatus.FORBIDDEN,
                "FORBIDDEN",
                "You do not have permission to perform this operation."
        );
    }
}
