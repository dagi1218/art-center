package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.LoginRequest;
import com.artcenter.identity.api.UserProfileResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AuthenticationServiceTest {

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginAttemptLimiter loginAttemptLimiter;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Test
    void validCredentialsIssueSessionTokensAndLoadRoles() {
        UserAccount user = createUser("abebe@example.com", "StrongPassword123!", true, true, "ACTIVE");

        AuthenticationService.LoginResult result = authenticationService.login(
                new LoginRequest("Abebe@Example.com", "StrongPassword123!")
        );

        UserProfileResponse profile = result.profile();
        assertThat(profile.id()).isEqualTo(user.getId());
        assertThat(profile.email()).isEqualTo("abebe@example.com");
        assertThat(profile.roles()).containsExactly("BUYER");
        assertThat(result.accessToken()).isNotBlank();
        assertThat(result.refreshToken()).isNotBlank();
        assertThat(refreshTokenRepository.findAll())
                .filteredOn(token -> token.getUserId().equals(user.getId()))
                .hasSize(1);
        assertThat(jwtTokenService.parseAccessToken(result.accessToken()).sessionId())
                .isEqualTo(refreshTokenRepository.findAll().stream()
                        .filter(token -> token.getUserId().equals(user.getId()))
                        .findFirst()
                        .orElseThrow()
                        .getId());
    }

    @Test
    void refreshRotatesTheSessionAndLogoutRevokesIt() {
        UserAccount user = createUser("refresh@example.com", "StrongPassword123!", true, true, "ACTIVE");
        AuthenticationService.LoginResult login = authenticationService.login(
                new LoginRequest("refresh@example.com", "StrongPassword123!")
        );

        AuthenticationService.LoginResult refreshed = authenticationService.refresh(login.refreshToken());
        assertThat(refreshed.accessToken()).isNotBlank();
        assertThat(refreshed.refreshToken()).isNotEqualTo(login.refreshToken());
        assertThat(refreshTokenRepository.findAll())
                .filteredOn(token -> token.getUserId().equals(user.getId()) && token.getRevokedAt() == null)
                .hasSize(1);

        authenticationService.logout(refreshed.refreshToken(), refreshed.accessToken());
        assertThat(refreshTokenRepository.findAll())
                .filteredOn(token -> token.getUserId().equals(user.getId()) && token.getRevokedAt() == null)
                .isEmpty();
        assertThatThrownBy(() -> authenticationService.refresh(refreshed.refreshToken()))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> {
                    DomainException domainException = (DomainException) exception;
                    assertThat(domainException.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(domainException.getCode()).isEqualTo("UNAUTHENTICATED");
                });
    }

    @Test
    void unknownEmailAndWrongPasswordShareTheSameSafeError() {
        createUser("known@example.com", "StrongPassword123!", true, true, "ACTIVE");

        assertThatThrownBy(() -> authenticationService.login(new LoginRequest("missing@example.com", "StrongPassword123!")))
                .isInstanceOf(DomainException.class)
                .satisfies(this::assertInvalidCredentials);
        assertThatThrownBy(() -> authenticationService.login(new LoginRequest("known@example.com", "WrongPassword123!")))
                .isInstanceOf(DomainException.class)
                .satisfies(this::assertInvalidCredentials);
    }

    @Test
    void unverifiedSuspendedAndDeactivatedAccountsAreDenied() {
        createUser("pending@example.com", "StrongPassword123!", false, false, "PENDING_VERIFICATION");
        createUser("suspended@example.com", "StrongPassword123!", true, true, "SUSPENDED");
        createUser("deactivated@example.com", "StrongPassword123!", true, true, "DEACTIVATED");

        assertThatThrownBy(() -> authenticationService.login(new LoginRequest("pending@example.com", "StrongPassword123!")))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> assertForbidden(exception, "ACCOUNT_NOT_VERIFIED"));
        assertThatThrownBy(() -> authenticationService.login(new LoginRequest("suspended@example.com", "StrongPassword123!")))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> assertForbidden(exception, "ACCOUNT_SUSPENDED"));
        assertThatThrownBy(() -> authenticationService.login(new LoginRequest("deactivated@example.com", "StrongPassword123!")))
                .isInstanceOf(DomainException.class)
                .satisfies(exception -> assertForbidden(exception, "ACCOUNT_DEACTIVATED"));
    }

    @Test
    void repeatedFailuresAreRateLimitedWithoutLeakingAccountState() {
        createUser("limited@example.com", "StrongPassword123!", true, true, "ACTIVE");
        loginAttemptLimiter.reset("limited@example.com");

        for (int attempt = 0; attempt < 5; attempt++) {
            assertThatThrownBy(() -> authenticationService.login(new LoginRequest("limited@example.com", "WrongPassword123!")))
                    .isInstanceOf(DomainException.class)
                    .satisfies(this::assertInvalidCredentials);
        }

        assertThatThrownBy(() -> authenticationService.login(new LoginRequest("limited@example.com", "StrongPassword123!")))
                .isInstanceOf(DomainException.class)
                .satisfies(this::assertInvalidCredentials);
    }

    private void assertInvalidCredentials(Throwable exception) {
        DomainException domainException = (DomainException) exception;
        assertThat(domainException.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(domainException.getCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(domainException.getMessage()).isEqualTo("Invalid email or password.");
    }

    private void assertForbidden(Throwable exception, String code) {
        DomainException domainException = (DomainException) exception;
        assertThat(domainException.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(domainException.getCode()).isEqualTo(code);
    }

    private UserAccount createUser(
            String email,
            String password,
            boolean emailVerified,
            boolean phoneVerified,
            String status
    ) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                email,
                "+2519" + String.format("%08d", Math.floorMod(id.hashCode(), 100_000_000)),
                "Abebe",
                "Bikila",
                emailVerified,
                phoneVerified,
                status
        );
        user.setPasswordHash(passwordEncoder.encode(password));
        userAccountRepository.save(user);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        return user;
    }
}
