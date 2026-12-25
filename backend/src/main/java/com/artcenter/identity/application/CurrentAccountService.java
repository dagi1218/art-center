package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.UpdateUserProfileRequest;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and updates the authenticated user's basic account profile (ART-17, ART-120).
 */
@Service
public class CurrentAccountService {

    private final CurrentUserPort currentUserPort;
    private final UserAccountRepository userAccountRepository;
    private final AuditTrailPort auditTrailPort;

    public CurrentAccountService(
            CurrentUserPort currentUserPort,
            UserAccountRepository userAccountRepository,
            AuditTrailPort auditTrailPort
    ) {
        this.currentUserPort = currentUserPort;
        this.userAccountRepository = userAccountRepository;
        this.auditTrailPort = auditTrailPort;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse currentProfile() {
        AuthenticatedUserSummary current = currentUserPort.requireCurrentUser();
        UserAccount user = userAccountRepository.findById(current.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.UNAUTHORIZED,
                        "UNAUTHENTICATED",
                        "Authentication is required."
                ));
        return UserProfileResponse.from(user, current.activeRoles());
    }

    @Transactional
    public UserProfileResponse updateProfile(UpdateUserProfileRequest request) {
        AuthenticatedUserSummary current = currentUserPort.requireCurrentUser();
        UserAccount user = userAccountRepository.findById(current.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.UNAUTHORIZED,
                        "UNAUTHENTICATED",
                        "Authentication is required."
                ));

        String firstName = normalizeName(request.firstName(), "First name");
        String lastName = normalizeName(request.lastName(), "Last name");
        String bio = request.bio() == null ? null : request.bio().trim();
        user.updateBasicProfile(firstName, lastName, bio);

        auditTrailPort.record(
                user.getId(),
                "PROFILE_UPDATED",
                "USER",
                user.getId().toString(),
                null,
                changedFields(request),
                "Basic account profile updated by the account owner"
        );
        return UserProfileResponse.from(user, current.activeRoles());
    }

    private String normalizeName(String value, String fieldName) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    fieldName + " must contain 1 to 100 characters."
            );
        }
        return trimmed;
    }

    private String changedFields(UpdateUserProfileRequest request) {
        StringBuilder fields = new StringBuilder();
        appendField(fields, "firstName", request.firstName());
        appendField(fields, "lastName", request.lastName());
        appendField(fields, "bio", request.bio());
        return fields.isEmpty() ? "none" : fields.toString();
    }

    private void appendField(StringBuilder fields, String name, String value) {
        if (value == null) {
            return;
        }
        if (!fields.isEmpty()) {
            fields.append(',');
        }
        fields.append(name);
    }
}
