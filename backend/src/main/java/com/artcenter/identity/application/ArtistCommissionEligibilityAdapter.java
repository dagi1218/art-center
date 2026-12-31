package com.artcenter.identity.application;

import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Identity adapter backing {@link ArtistCommissionEligibilityPort}.
 */
@Component
public class ArtistCommissionEligibilityAdapter implements ArtistCommissionEligibilityPort {

    private final ProfessionalCredentialStatusPort credentialStatuses;
    private final ArtistProfileRepository artistProfileRepository;

    public ArtistCommissionEligibilityAdapter(
            ProfessionalCredentialStatusPort credentialStatuses,
            ArtistProfileRepository artistProfileRepository
    ) {
        this.credentialStatuses = credentialStatuses;
        this.artistProfileRepository = artistProfileRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public CommissionEligibility checkEligibility(UUID artistId) {
        if (artistId == null) {
            return CommissionEligibility.NOT_APPROVED;
        }
        ProfessionalCredentialStatus status = credentialStatuses.getStatus(ProfessionalAccountType.ARTIST, artistId);
        if (!status.currentlyValid()) {
            if ("ACTIVE".equalsIgnoreCase(status.authorizationState())
                    && "APPROVED".equalsIgnoreCase(status.applicationStatus())) {
                return CommissionEligibility.ROLE_INACTIVE;
            }
            return CommissionEligibility.NOT_APPROVED;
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
