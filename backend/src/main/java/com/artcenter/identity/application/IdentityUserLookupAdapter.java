package com.artcenter.identity.application;

import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Identity adapter backing UserLookupPort.
 */
@Component
public class IdentityUserLookupAdapter implements UserLookupPort {

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;

    public IdentityUserLookupAdapter(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
    }

    @Override
    public boolean existsById(UUID userId) {
        return userId != null && userAccountRepository.existsById(userId);
    }

    @Override
    public Optional<UUID> findUserIdByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }

        return userAccountRepository.findByEmailIgnoreCase(email.trim())
                .map(UserAccount::getId);
    }

    @Override
    public boolean isEligibleArtist(UUID userId) {
        if (userId == null) {
            return false;
        }

        boolean activeAccount = userAccountRepository.findById(userId)
                .map(account -> "ACTIVE".equalsIgnoreCase(account.getAccountStatus()))
                .orElse(false);

        if (!activeAccount) {
            return false;
        }

        return userRoleRepository.findByUserIdAndRoleType(userId, "ARTIST")
                .map(role -> "ACTIVE".equalsIgnoreCase(role.getAuthorizationState()))
                .orElse(false);
    }
}