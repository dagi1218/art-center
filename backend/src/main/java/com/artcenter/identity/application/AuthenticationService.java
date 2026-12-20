package com.artcenter.identity.application;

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
 * Authenticates email/password credentials and issues the ART-16 cookie session.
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
    private final String dummyPasswordHash;

    public AuthenticationService(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            LoginAttemptLimiter loginAttemptLimiter
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.dummyPasswordHash = passwordEncoder.encode("artcenter-dummy-password");
    }

    @Transactional
    public LoginResult login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (loginAttemptLimiter.isBlocked(email)) {
            throw invalidCredentials();
        }

        UserAccount user = userAccountRepository.findByEmailIgnoreCase(email).orElse(null);
        String passwordHash = user == null || user.getPasswordHash() == null
                ? dummyPasswordHash
                : user.getPasswordHash();
        boolean passwordMatches = passwordEncoder.matches(request.password(), passwordHash);
        if (user == null || user.getPasswordHash() == null || !passwordMatches) {
            loginAttemptLimiter.recordFailure(email);
            throw invalidCredentials();
        }

        denyIfNotPermitted(user);
        loginAttemptLimiter.reset(email);

        Set<String> roles = userRoleRepository
                .findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE")
                .stream()
                .map(UserRole::getRoleType)
                .collect(Collectors.toUnmodifiableSet());

        JwtTokenService.IssuedToken accessToken = jwtTokenService.issueAccessToken(user.getId(), roles);
        JwtTokenService.IssuedToken refreshToken = jwtTokenService.issueRefreshToken(user.getId());
        refreshTokenRepository.save(new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                TokenHashes.sha256(refreshToken.value()),
                refreshToken.expiresAt()
        ));

        return new LoginResult(
                UserProfileResponse.from(user, roles),
                accessToken.value(),
                refreshToken.value()
        );
    }

    private void denyIfNotPermitted(UserAccount user) {
        String status = user.getAccountStatus();
        if ("SUSPENDED".equals(status)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED", "This account is suspended.");
        }
        if ("DEACTIVATED".equals(status)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ACCOUNT_DEACTIVATED", "This account is deactivated.");
        }
        if (!"ACTIVE".equals(status) || !user.isEmailVerified() || !user.isPhoneVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_VERIFIED",
                    "This account is not permitted to authenticate until verification is complete."
            );
        }
    }

    private DomainException invalidCredentials() {
        return new DomainException(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
    }

    public record LoginResult(UserProfileResponse profile, String accessToken, String refreshToken) {
    }
}
