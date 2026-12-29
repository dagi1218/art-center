package com.artcenter.identity.application;

import java.util.Optional;
import java.util.UUID;

/**
 * Minimal user display-name lookup port decoupling trust/other modules from UserAccountRepository.
 */
public interface UserDisplayNameLookupPort {
    Optional<String> findDisplayNameById(UUID userId);
}
