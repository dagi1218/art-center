package com.artcenter.identity.application;

import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Resolves the display name from the artist's public profile (ART-116),
 * falling back to their APPROVED artist application (ART-2).
 */
@Component
public class ArtistDisplayNameAdapter implements ArtistDisplayNamePort {

    private final ArtistProfileRepository profileRepository;
    private final ArtistApplicationRepository applicationRepository;

    public ArtistDisplayNameAdapter(
            ArtistProfileRepository profileRepository,
            ArtistApplicationRepository applicationRepository
    ) {
        this.profileRepository = profileRepository;
        this.applicationRepository = applicationRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> findApprovedDisplayName(UUID userId) {
        Optional<String> fromProfile = profileRepository.findById(userId)
                .map(ArtistProfile::getDisplayName)
                .filter(name -> name != null && !name.isBlank());
        if (fromProfile.isPresent()) {
            return fromProfile;
        }
        return applicationRepository
                .findByApplicantIdAndStatus(userId, ApplicationStatus.APPROVED)
                .map(ArtistApplication::getDisplayName);
    }
}
