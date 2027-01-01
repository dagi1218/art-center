package com.artcenter.identity.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ActiveCuratorService implements ActiveCuratorPort {
    private final ProfessionalCredentialStatusPort credentialStatuses;

    public ActiveCuratorService(ProfessionalCredentialStatusPort credentialStatuses) {
        this.credentialStatuses = credentialStatuses;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveCurator(UUID userId) {
        return credentialStatuses.getStatus(ProfessionalAccountType.CURATOR, userId).currentlyValid();
    }
}
