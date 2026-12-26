package com.artcenter.sales.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.artcenter.sales.api.CommissionResponse;
import com.artcenter.sales.api.CreateCommissionRequest;
import com.artcenter.sales.api.UpdateCommissionRequest;
import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.domain.CommissionStatus;
import com.artcenter.sales.infrastructure.CommissionRequestRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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

        return CommissionResponse.from(commissionRepository.save(commission));
    }

    public CommissionResponse updateCommission(
            UUID commissionId,
            UpdateCommissionRequest request
    ) {
        UUID currentUserId = currentUserPort.requireCurrentUser().id();

        CommissionRequest commission = commissionRepository.findById(commissionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "COMMISSION_NOT_FOUND",
                        "Commission request was not found."
                ));

        switch (request.action()) {
            case PROPOSE_TERMS -> {
                requireArtist(commission, currentUserId);
                requireStatus(commission, CommissionStatus.REQUESTED);

                BigDecimal proposedPrice = request.proposedPriceEtb();
                if (proposedPrice == null
                        || proposedPrice.compareTo(new BigDecimal("100.00")) < 0) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "COMMISSION_INVALID_PROPOSED_PRICE",
                            "A proposed price of at least ETB 100 is required."
                    );
                }

                commission.proposeTerms(proposedPrice);
            }

            case ACCEPT -> {
                requireBuyer(commission, currentUserId);
                requireStatus(commission, CommissionStatus.PROPOSED);
                commission.acceptTerms();
            }

            case UPDATE_PROGRESS -> {
                requireArtist(commission, currentUserId);

                if (commission.getStatus() != CommissionStatus.AGREED
                        && commission.getStatus() != CommissionStatus.IN_PROGRESS) {
                    throw invalidTransition();
                }

                commission.updateProgress(request.progressNote());
            }

            case CANCEL -> {
                requireParticipant(commission, currentUserId);

                if (commission.getStatus() == CommissionStatus.COMPLETED
                        || commission.getStatus() == CommissionStatus.CANCELLED) {
                    throw invalidTransition();
                }

                commission.cancel();
            }
        }

        return CommissionResponse.from(commissionRepository.save(commission));
    }

    private void requireArtist(CommissionRequest commission, UUID userId) {
        if (!commission.getArtistId().equals(userId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ARTIST_ONLY",
                    "Only the assigned artist can perform this action."
            );
        }
    }

    private void requireBuyer(CommissionRequest commission, UUID userId) {
        if (!commission.getBuyerId().equals(userId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_BUYER_ONLY",
                    "Only the requesting buyer can perform this action."
            );
        }
    }

    private void requireParticipant(CommissionRequest commission, UUID userId) {
        if (!commission.getBuyerId().equals(userId)
                && !commission.getArtistId().equals(userId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "COMMISSION_ACCESS_DENIED",
                    "You are not a participant in this commission."
            );
        }
    }

    private void requireStatus(
            CommissionRequest commission,
            CommissionStatus expected
    ) {
        if (commission.getStatus() != expected) {
            throw invalidTransition();
        }
    }

    private DomainException invalidTransition() {
        return new DomainException(
                HttpStatus.CONFLICT,
                "COMMISSION_INVALID_TRANSITION",
                "This action is not allowed for the commission's current status."
        );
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
