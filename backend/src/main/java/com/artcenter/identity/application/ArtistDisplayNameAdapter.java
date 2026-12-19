package com.artcenter.identity.application;

import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Resolves the display name from the user's APPROVED artist application.
 */
@Component
public class ArtistDisplayNameAdapter implements ArtistDisplayNamePort {

    private final ArtistApplicationRepository applicationRepository;

    public ArtistDisplayNameAdapter(ArtistApplicationRepository applicationRepository) {
        this.applicationRepository = applicationRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> findApprovedDisplayName(UUID userId) {
        return applicationRepository
                .findByApplicantIdAndStatus(userId, ApplicationStatus.APPROVED)
                .map(ArtistApplication::getDisplayName);
    }
}