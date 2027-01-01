package com.artcenter.identity.application;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ProfessionalAccountLookupPort {
    Optional<ProfessionalAccountSummary> findPublicAccount(ProfessionalAccountType accountType, UUID accountId);

    Set<UUID> findPublicAccountIds(ProfessionalAccountType accountType, Set<UUID> accountIds);
}
