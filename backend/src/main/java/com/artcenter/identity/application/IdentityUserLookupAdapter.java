package com.artcenter.identity.application;

import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Identity adapter backing {@link UserLookupPort}.
 */
@Component
public class IdentityUserLookupAdapter implements UserLookupPort {

    private final UserAccountRepository userAccountRepository;

    public IdentityUserLookupAdapter(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    public boolean existsById(UUID userId) {
        return userId != null && userAccountRepository.existsById(userId);
    }
}
