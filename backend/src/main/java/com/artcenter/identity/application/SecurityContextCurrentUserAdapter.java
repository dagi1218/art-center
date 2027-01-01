package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Resolves the caller from Spring Security context against persisted user/role records.
 */
@Component
public class SecurityContextCurrentUserAdapter implements CurrentUserPort {

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;

    public SecurityContextCurrentUserAdapter(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
    }

    @Override
    public AuthenticatedUserSummary requireCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new DomainException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required.");
        }

        UserAccount user = resolveUser(auth.getName())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.UNAUTHORIZED,
                        "ACCOUNT_NOT_FOUND",
                        "Authenticated account could not be resolved."
                ));

        return toSummary(user);
    }

    @Override
    public Optional<AuthenticatedUserSummary> findCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        return resolveUser(auth.getName()).map(this::toSummary);
    }

    private AuthenticatedUserSummary toSummary(UserAccount user) {
        Set<String> activeRoles = userRoleRepository
                .findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE")
                .stream()
                .map(UserRole::getRoleType)
                .collect(Collectors.toUnmodifiableSet());

        return new AuthenticatedUserSummary(
                user.getId(),
                user.getEmail(),
                user.isEmailVerified(),
                user.isPhoneVerified(),
                user.getAccountStatus(),
                activeRoles
        );
    }

    private Optional<UserAccount> resolveUser(String principalName) {
        if (principalName == null || principalName.isBlank()) {
            return Optional.empty();
        }
        try {
            return userAccountRepository.findById(UUID.fromString(principalName));
        } catch (IllegalArgumentException ignored) {
            return userAccountRepository.findByEmailIgnoreCase(principalName.trim());
        }
    }
}
