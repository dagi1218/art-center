package com.artcenter.identity.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ActiveArtistService implements ActiveArtistPort {
    private final ProfessionalCredentialStatusPort credentialStatuses;

    public ActiveArtistService(ProfessionalCredentialStatusPort credentialStatuses) {
        this.credentialStatuses = credentialStatuses;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveArtist(UUID userId) {
        return credentialStatuses.getStatus(ProfessionalAccountType.ARTIST, userId).currentlyValid();
    }
}
