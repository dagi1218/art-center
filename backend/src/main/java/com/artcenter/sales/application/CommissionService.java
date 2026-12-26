package com.artcenter.sales.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.ArtistCommissionEligibilityPort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.sales.api.CommissionResponse;
import com.artcenter.sales.api.CreateCommissionRequest;
import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.infrastructure.CommissionRequestRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
@Transactional
public class CommissionService {

    private final CommissionRequestRepository commissionRepository;
    private final CurrentUserPort currentUserPort;
    private final ArtistCommissionEligibilityPort artistEligibilityPort;

    public CommissionService(
            CommissionRequestRepository commissionRepository,
            CurrentUserPort currentUserPort,
            ArtistCommissionEligibilityPort artistEligibilityPort
    ) {
        this.commissionRepository = commissionRepository;
        this.currentUserPort = currentUserPort;
        this.artistEligibilityPort = artistEligibilityPort;
    }

    public CommissionResponse createCommission(CreateCommissionRequest request) {
        AuthenticatedUserSummary buyer = currentUserPort.requireCurrentUser();

        if (!"ACTIVE".equalsIgnoreCase(buyer.accountStatus())) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Your account must be active to submit a commission request."
            );
        }

        if (!buyer.hasRole("BUYER")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "BUYER_ROLE_REQUIRED",
                    "An active buyer role is required to submit a commission request."
            );
        }

        UUID buyerId = buyer.id();
        UUID artistId = request.artistId();

        if (buyerId.equals(artistId)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "COMMISSION_SELF_REQUEST",
                    "You cannot submit a commission request to yourself."
            );
        }

        if (request.targetDate() != null && request.targetDate().isBefore(LocalDate.now())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "COMMISSION_INVALID_TARGET_DATE",
                    "Target date cannot be in the past."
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
        ArtistCommissionEligibilityPort.CommissionEligibility eligibility =
                artistEligibilityPort.checkEligibility(artistId);

        switch (eligibility) {
            case ELIGIBLE -> {
            }
            case NOT_APPROVED -> throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ARTIST_NOT_APPROVED",
                    "The selected artist is not an approved artist."
            );
            case ROLE_INACTIVE -> throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ARTIST_NOT_ACTIVE",
                    "The selected artist does not have an active artist role."
            );
            case NOT_ACCEPTING_COMMISSIONS -> throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ARTIST_NOT_ACCEPTING_COMMISSIONS",
                    "The selected artist is not currently accepting commissions."
            );
        }
    }
}
