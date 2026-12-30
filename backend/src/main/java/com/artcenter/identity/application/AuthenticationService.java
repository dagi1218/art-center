package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.LoginRequest;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.RefreshToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Authenticates email/password credentials and manages the ART-16/ART-18 cookie session.
 */
@Service
public class AuthenticationService {

    private static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password.";

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final AuditTrailPort auditTrailPort;
    private final String dummyPasswordHash;

    public AuthenticationService(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            LoginAttemptLimiter loginAttemptLimiter,
            AuditTrailPort auditTrailPort
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.auditTrailPort = auditTrailPort;
        this.dummyPasswordHash = passwordEncoder.encode("artcenter-dummy-password");
    }

    @Transactional
    public LoginResult login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (loginAttemptLimiter.isBlocked(email)) {
            recordLoginFailure(null, email, "Login blocked after repeated failures");
            throw invalidCredentials();
        }

        UserAccount user = userAccountRepository.findByEmailIgnoreCase(email).orElse(null);
        String passwordHash = user == null || user.getPasswordHash() == null
                ? dummyPasswordHash
                : user.getPasswordHash();
        boolean passwordMatches = passwordEncoder.matches(request.password(), passwordHash);
        if (user == null || user.getPasswordHash() == null || !passwordMatches) {
            loginAttemptLimiter.recordFailure(email);
            recordLoginFailure(user == null ? null : user.getId(), email, "Invalid credentials");
            throw invalidCredentials();
        }

        denyIfNotPermitted(user);
        loginAttemptLimiter.reset(email);

        LoginResult session = issueSession(user, activeRoles(user.getId()));
        auditTrailPort.record(
                user.getId(),
                "LOGIN_SUCCEEDED",
                "USER",
                user.getId().toString(),
                null,
                user.getAccountStatus(),
                "Authenticated session issued"
        );
        return session;
    }

    @Transactional
    public LoginResult establishSession(UserAccount user) {
        denyIfNotPermitted(user);
        LoginResult session = issueSession(user, activeRoles(user.getId()));
        auditTrailPort.record(
                user.getId(),
                "LOGIN_SUCCEEDED",
                "USER",
                user.getId().toString(),
                null,
                user.getAccountStatus(),
                "Authenticated session issued"
        );
        return session;
    }

    @Transactional
    public LoginResult refresh(String refreshCookie) {
        RefreshToken stored = requireUsableRefreshToken(refreshCookie);
        UserAccount user = userAccountRepository.findById(stored.getUserId()).orElseThrow(this::unauthenticated);
        if (!isPermitted(user) && !user.isModerationSuspended()) {
            stored.revoke();
            throw unauthenticated();
        }

        stored.revoke();
        Set<String> roles = activeRoles(user.getId());
        return issueSession(user, roles);
    }

    @Transactional
    public void logout(String refreshCookie, String accessCookie) {
        RefreshToken stored = findRefreshToken(refreshCookie).orElse(null);
        if (stored != null && stored.isUsable()) {
            stored.revoke();
            recordLogout(stored.getUserId());
            return;
        }
        if (stored != null && stored.getRevokedAt() != null) {
            revokeActiveSessions(stored.getUserId());
            throw unauthenticated();
        }

        UUID sessionId = sessionIdFromAccessCookie(accessCookie);
        RefreshToken session = refreshTokenRepository.findById(sessionId).orElseThrow(this::unauthenticated);
        if (!session.isUsable()) {
            throw unauthenticated();
        }
        session.revoke();
        recordLogout(session.getUserId());
    }

    private LoginResult issueSession(UserAccount user, Set<String> roles) {
        UUID sessionId = UUID.randomUUID();
        JwtTokenService.IssuedToken refreshToken = jwtTokenService.issueRefreshToken(user.getId());
        refreshTokenRepository.save(new RefreshToken(
                sessionId,
                user.getId(),
                TokenHashes.sha256(refreshToken.value()),
                refreshToken.expiresAt()
        ));
        JwtTokenService.IssuedToken accessToken = jwtTokenService.issueAccessToken(user.getId(), roles, sessionId);
        return new LoginResult(
                UserProfileResponse.from(user, roles),
                accessToken.value(),
                refreshToken.value()
        );
    }

    private RefreshToken requireUsableRefreshToken(String refreshCookie) {
        RefreshToken stored = findRefreshToken(refreshCookie).orElseThrow(this::unauthenticated);
        if (stored.getRevokedAt() != null) {
            revokeActiveSessions(stored.getUserId());
            throw unauthenticated();
        }
        if (!stored.isUsable()) {
            stored.revoke();
            throw unauthenticated();
        }
        try {
            UUID userId = jwtTokenService.parseRefreshToken(refreshCookie);
            if (!userId.equals(stored.getUserId())) {
                stored.revoke();
                throw unauthenticated();
            }
        } catch (IllegalArgumentException ex) {
            stored.revoke();
            throw unauthenticated();
        }
        return stored;
    }

    private java.util.Optional<RefreshToken> findRefreshToken(String refreshCookie) {
        if (refreshCookie == null || refreshCookie.isBlank()) {
            return java.util.Optional.empty();
        }
        return refreshTokenRepository.findByTokenHash(TokenHashes.sha256(refreshCookie));
    }

    private UUID sessionIdFromAccessCookie(String accessCookie) {
        if (accessCookie == null || accessCookie.isBlank()) {
            throw unauthenticated();
        }
        try {
            return jwtTokenService.parseAccessToken(accessCookie).sessionId();
        } catch (IllegalArgumentException ex) {
            throw unauthenticated();
        }
    }

    private void revokeActiveSessions(UUID userId) {
        refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(userId).forEach(RefreshToken::revoke);
    }

    private Set<String> activeRoles(UUID userId) {
        return userRoleRepository
                .findAllByUserIdAndAuthorizationState(userId, "ACTIVE")
                .stream()
                .map(UserRole::getRoleType)
                .collect(Collectors.toUnmodifiableSet());
    }

    private boolean isPermitted(UserAccount user) {
        return "ACTIVE".equals(user.getAccountStatus()) && user.isEmailVerified() && user.isPhoneVerified();
    }

    private void denyIfNotPermitted(UserAccount user) {
        String status = user.getAccountStatus();
        if ("SUSPENDED".equals(status)) {
            recordLoginFailure(user.getId(), user.getId().toString(), "ACCOUNT_SUSPENDED");
            throw new DomainException(HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED", "This account is suspended.");
        }
        if ("DEACTIVATED".equals(status)) {
            recordLoginFailure(user.getId(), user.getId().toString(), "ACCOUNT_DEACTIVATED");
            throw new DomainException(HttpStatus.FORBIDDEN, "ACCOUNT_DEACTIVATED", "This account is deactivated.");
        }
        if ("ANONYMIZED".equals(status)) {
            recordLoginFailure(user.getId(), user.getId().toString(), "ACCOUNT_ANONYMIZED");
            throw new DomainException(HttpStatus.FORBIDDEN, "ACCOUNT_ANONYMIZED", "This account has been anonymized.");
        }
        if (!isPermitted(user)) {
            recordLoginFailure(user.getId(), user.getId().toString(), "ACCOUNT_NOT_VERIFIED");
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_VERIFIED",
                    "This account is not permitted to authenticate until verification is complete."
            );
        }
    }

    private void recordLoginFailure(UUID actorId, String targetId, String reason) {
        auditTrailPort.recordCommitted(
                actorId,
                "LOGIN_FAILED",
                "USER",
                targetId,
                null,
                null,
                reason
        );
    }

    private void recordLogout(UUID userId) {
        auditTrailPort.record(
                userId,
                "LOGOUT",
                "USER",
                userId.toString(),
                "AUTHENTICATED",
                "SIGNED_OUT",
                "Session revoked"
        );
    }

    private DomainException invalidCredentials() {
        return new DomainException(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
    }

    private DomainException unauthenticated() {
        return new DomainException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required.");
    }

    public record LoginResult(UserProfileResponse profile, String accessToken, String refreshToken) {
    }
}
