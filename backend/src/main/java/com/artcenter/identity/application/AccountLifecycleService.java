package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.LoginRequest;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.AccountLifecycleEvent;
import com.artcenter.identity.domain.RefreshToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.AccountLifecycleEventRepository;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Account deactivation, administrative suspension, and reinstatement (ART-21).
 * Commercial and auction records are retained; deactivation is blocked while obligations remain.
 */
@Service
public class AccountLifecycleService {

    private final CurrentUserPort currentUserPort;
    private final AuthorizationService authorizationService;
    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccountLifecycleEventRepository lifecycleEventRepository;
    private final AccountObligationQuery obligationQuery;
    private final AuditTrailPort auditTrailPort;
    private final PasswordEncoder passwordEncoder;

    public AccountLifecycleService(
            CurrentUserPort currentUserPort,
            AuthorizationService authorizationService,
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            RefreshTokenRepository refreshTokenRepository,
            AccountLifecycleEventRepository lifecycleEventRepository,
            AccountObligationQuery obligationQuery,
            AuditTrailPort auditTrailPort,
            PasswordEncoder passwordEncoder
    ) {
        this.currentUserPort = currentUserPort;
        this.authorizationService = authorizationService;
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.lifecycleEventRepository = lifecycleEventRepository;
        this.obligationQuery = obligationQuery;
        this.auditTrailPort = auditTrailPort;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserProfileResponse deactivateCurrentAccount() {
        AuthenticatedUserSummary current = currentUserPort.requireCurrentUser();
        UserAccount user = requireUser(current.id());
        if (!"ACTIVE".equals(user.getAccountStatus())) {
            throw conflict("ACCOUNT_NOT_ACTIVE", "Only an active account can be deactivated.");
        }

        List<String> obligations = obligationQuery.outstandingObligations(user.getId());
        if (!obligations.isEmpty()) {
            throw conflict(
                    "ACCOUNT_HAS_OUTSTANDING_OBLIGATIONS",
                    "Deactivation is blocked while these obligations remain: " + String.join(", ", obligations) + "."
            );
        }

        String previous = user.getAccountStatus();
        user.deactivate();
        revokeSessions(user.getId());
        recordChange(user.getId(), previous, "DEACTIVATED", user.getId(), "Account owner requested temporary deactivation");
        return UserProfileResponse.from(user, current.activeRoles());
    }

    @Transactional
    public UserProfileResponse reactivateOwnAccount(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        UserAccount user = userAccountRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null || user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new DomainException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS",
                    "Invalid email or password."
            );
        }
        if ("SUSPENDED".equals(user.getAccountStatus())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_SUSPENDED",
                    "This account is suspended."
            );
        }
        if (!"DEACTIVATED".equals(user.getAccountStatus())) {
            throw conflict("ACCOUNT_NOT_DEACTIVATED", "Only a deactivated account can be reactivated by its owner.");
        }

        String previous = user.getAccountStatus();
        user.reinstate();
        recordChange(user.getId(), previous, user.getAccountStatus(), user.getId(), "Account owner reactivated a temporary deactivation");
        return UserProfileResponse.from(user, activeRoles(user.getId()));
    }

    @Transactional
    public UserProfileResponse suspendAccount(UUID userId, String reason) {
        AuthenticatedUserSummary admin = authorizationService.requireRole("ADMIN");
        if (admin.id().equals(userId)) {
            throw conflict("ACCOUNT_SELF_SUSPEND_FORBIDDEN", "An administrator cannot suspend their own account.");
        }
        UserAccount user = requireUser(userId);
        if ("SUSPENDED".equals(user.getAccountStatus())) {
            throw conflict("ACCOUNT_ALREADY_SUSPENDED", "This account is already suspended.");
        }

        String previous = user.getAccountStatus();
        user.suspend(admin.id(), reason.trim());
        revokeSessions(user.getId());
        recordChange(user.getId(), previous, "SUSPENDED", admin.id(), reason.trim());
        return UserProfileResponse.from(user, activeRoles(user.getId()));
    }

    @Transactional
    public UserProfileResponse reinstateAccount(UUID userId, String reason) {
        AuthenticatedUserSummary admin = authorizationService.requireRole("ADMIN");
        UserAccount user = requireUser(userId);
        if ("ANONYMIZED".equals(user.getAccountStatus())) {
            throw conflict("ACCOUNT_ANONYMIZED", "An anonymized account cannot be reinstated.");
        }
        if (!"SUSPENDED".equals(user.getAccountStatus()) && !"DEACTIVATED".equals(user.getAccountStatus())) {
            throw conflict("ACCOUNT_NOT_RESTRICTED", "Only a deactivated or suspended account can be reinstated.");
        }

        String previous = user.getAccountStatus();
        user.reinstate();
        recordChange(user.getId(), previous, user.getAccountStatus(), admin.id(), reason.trim());
        return UserProfileResponse.from(user, activeRoles(user.getId()));
    }

    private UserAccount requireUser(UUID userId) {
        return userAccountRepository.findById(userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "ACCOUNT_NOT_FOUND",
                        "The account could not be found."
                ));
    }

    private void revokeSessions(UUID userId) {
        refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(userId).forEach(RefreshToken::revoke);
    }

    private void recordChange(UUID userId, String previous, String next, UUID actorId, String reason) {
        lifecycleEventRepository.save(new AccountLifecycleEvent(
                UUID.randomUUID(),
                userId,
                previous,
                next,
                actorId,
                reason
        ));
        auditTrailPort.record(
                actorId,
                "ACCOUNT_STATUS_CHANGED",
                "USER",
                userId.toString(),
                previous,
                next,
                reason
        );
    }

    private Set<String> activeRoles(UUID userId) {
        return userRoleRepository.findAllByUserIdAndAuthorizationState(userId, "ACTIVE")
                .stream()
                .map(UserRole::getRoleType)
                .collect(Collectors.toUnmodifiableSet());
    }

    private DomainException conflict(String code, String message) {
        return new DomainException(HttpStatus.CONFLICT, code, message);
    }
}
