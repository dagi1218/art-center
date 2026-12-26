package com.artcenter.sales.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.artcenter.sales.api.CommissionResponse;
import com.artcenter.sales.api.CreateCommissionRequest;
import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.infrastructure.CommissionRequestRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class CommissionService {

    private final CommissionRequestRepository commissionRepository;
    private final CurrentUserPort currentUserPort;
    private final ArtistApplicationRepository applicationRepository;
    private final UserRoleRepository userRoleRepository;
    private final ArtistProfileRepository artistProfileRepository;

    public CommissionService(
            CommissionRequestRepository commissionRepository,
            CurrentUserPort currentUserPort,
            ArtistApplicationRepository applicationRepository,
            UserRoleRepository userRoleRepository,
            ArtistProfileRepository artistProfileRepository
    ) {
        this.commissionRepository = commissionRepository;
        this.currentUserPort = currentUserPort;
        this.applicationRepository = applicationRepository;
        this.userRoleRepository = userRoleRepository;
        this.artistProfileRepository = artistProfileRepository;
    }

    public CommissionResponse createCommission(CreateCommissionRequest request) {
        UUID buyerId = currentUserPort.requireCurrentUser().id();
        UUID artistId = request.artistId();

        if (buyerId.equals(artistId)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "COMMISSION_SELF_REQUEST",
                    "You cannot submit a commission request to yourself."
            );
        }

        validateArtistEligibility(artistId);

        CommissionRequest commission = CommissionRequest.create(
                UUID.randomUUID(),
                buyerId,
                artistId,
                request.brief().trim(),
                request.budgetEtb(),
                request.targetDate()
        );

        CommissionRequest saved = commissionRepository.save(commission);
        return CommissionResponse.from(saved);
    }

    private void validateArtistEligibility(UUID artistId) {
        boolean approved = applicationRepository
                .findByApplicantIdAndStatus(artistId, ApplicationStatus.APPROVED)
                .isPresent();

        if (!approved) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ARTIST_NOT_APPROVED",
                    "The selected artist is not an approved artist."
            );
        }

        boolean activeArtistRole = userRoleRepository
                .findByUserIdAndRoleType(artistId, "ARTIST")
                .map(role -> role.isActive())
                .orElse(false);

        if (!activeArtistRole) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ARTIST_NOT_ACTIVE",
                    "The selected artist does not have an active artist role."
            );
        }

        boolean acceptingCommissions = artistProfileRepository
                .findById(artistId)
                .map(profile -> profile.isOpenForCommissions())
                .orElse(false);

        if (!acceptingCommissions) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ARTIST_NOT_ACCEPTING_COMMISSIONS",
                    "The selected artist is not currently accepting commissions."
            );
        }
    }
}
