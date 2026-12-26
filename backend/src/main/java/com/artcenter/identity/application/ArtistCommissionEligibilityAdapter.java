package com.artcenter.identity.application;

import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Identity adapter backing {@link ArtistCommissionEligibilityPort}.
 */
@Component
public class ArtistCommissionEligibilityAdapter implements ArtistCommissionEligibilityPort {

    private final ArtistApplicationRepository applicationRepository;
    private final UserRoleRepository userRoleRepository;
    private final ArtistProfileRepository artistProfileRepository;

    public ArtistCommissionEligibilityAdapter(
            ArtistApplicationRepository applicationRepository,
            UserRoleRepository userRoleRepository,
            ArtistProfileRepository artistProfileRepository
    ) {
        this.applicationRepository = applicationRepository;
        this.userRoleRepository = userRoleRepository;
        this.artistProfileRepository = artistProfileRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public CommissionEligibility checkEligibility(UUID artistId) {
        if (artistId == null) {
            return CommissionEligibility.NOT_APPROVED;
        }
        boolean approved = applicationRepository
                .findByApplicantIdAndStatus(artistId, ApplicationStatus.APPROVED)
                .isPresent();
        if (!approved) {
            return CommissionEligibility.NOT_APPROVED;
        }

        boolean activeArtistRole = userRoleRepository
                .findByUserIdAndRoleType(artistId, "ARTIST")
                .map(role -> role.isActive())
                .orElse(false);
        if (!activeArtistRole) {
            return CommissionEligibility.ROLE_INACTIVE;
        }

        boolean acceptingCommissions = artistProfileRepository
                .findById(artistId)
                .map(profile -> profile.isOpenForCommissions())
                .orElse(false);
        if (!acceptingCommissions) {
            return CommissionEligibility.NOT_ACCEPTING_COMMISSIONS;
        }

        return CommissionEligibility.ELIGIBLE;
    }
}
