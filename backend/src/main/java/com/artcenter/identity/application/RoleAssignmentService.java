package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Assigns and updates professional roles on a single account (ART-20).
 * Approval workflows call this service; a role name alone never grants privileges.
 */
@Service
public class RoleAssignmentService {

    static final Set<String> KNOWN_ROLES = Set.of("BUYER", "ARTIST", "CURATOR", "INSTITUTION_REP", "ADMIN");
    static final Set<String> KNOWN_STATES = Set.of("PENDING", "ACTIVE", "REJECTED", "SUSPENDED", "REVOKED");

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final AuditTrailPort auditTrailPort;

    public RoleAssignmentService(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            AuditTrailPort auditTrailPort
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.auditTrailPort = auditTrailPort;
    }

    @Transactional
    public UserRole assignRole(UUID userId, String roleType, String authorizationState, UUID actorId, String reason) {
        requireAccount(userId);
        String role = normalize(roleType, KNOWN_ROLES, "UNKNOWN_ROLE", "Unknown role type.");
        String state = normalize(authorizationState, KNOWN_STATES, "UNKNOWN_AUTHORIZATION_STATE",
                "Unknown role authorization state.");

        UserRole assignment = userRoleRepository.findByUserIdAndRoleType(userId, role).orElse(null);
        String previousState = assignment == null ? null : assignment.getAuthorizationState();
        if (assignment == null) {
            assignment = userRoleRepository.save(new UserRole(UUID.randomUUID(), userId, role, state));
        } else if (!state.equals(assignment.getAuthorizationState())) {
            assignment.changeAuthorizationState(state);
        }

        if (previousState == null || !state.equals(previousState)) {
            auditTrailPort.record(
                    actorId,
                    "ROLE_AUTHORIZATION_CHANGED",
                    "USER_ROLE",
                    userId + ":" + role,
                    previousState,
                    state,
                    reason
            );
        }
        return assignment;
    }

    private void requireAccount(UUID userId) {
        if (!userAccountRepository.existsById(userId)) {
            throw new DomainException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "The account was not found.");
        }
    }

    private String normalize(String value, Set<String> allowed, String code, String message) {
        if (value == null || value.isBlank()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, code, message);
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, code, message);
        }
        return normalized;
    }
}
