package com.artcenter.auction.application;

import com.artcenter.auction.api.AuctionResponse;
import com.artcenter.auction.api.ExtendAuctionRequest;
import com.artcenter.auction.api.CreateAuctionRequest;
import com.artcenter.auction.api.UpdateAuctionPricingRequest;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.domain.AuctionParticipationStatus;
import com.artcenter.artwork.application.ArtworkStatusService;
import com.artcenter.artwork.application.ArtworkVisibilityPolicy;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.communication.application.PlatformNotificationEvent;
import com.artcenter.communication.domain.NotificationCategory;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.sales.application.SalesCommitmentPort;

import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class AuctionService {

    private static final List<AuctionStatus> PUBLIC_AUCTION_STATUSES = List.of(
            AuctionStatus.SCHEDULED,
            AuctionStatus.ACTIVE,
            AuctionStatus.PAUSED,
            AuctionStatus.CLOSED
    );

    private final AuctionRepository auctionRepository;
    private final ArtworkRepository artworkRepository;
    private final CurrentUserPort currentUserPort;
    private final AuctionPricingValidator pricingValidator;
    private final ArtworkStatusService artworkStatusService;
    private final ArtworkVisibilityPolicy visibilityPolicy;
        private final BidRepository bidRepository;
        private final SalesCommitmentPort salesCommitmentPort;
        private final AuditTrailPort auditTrail;
        private final ApplicationEventPublisher eventPublisher;

    public AuctionService(
            AuctionRepository auctionRepository,
            ArtworkRepository artworkRepository,
            CurrentUserPort currentUserPort,
            AuctionPricingValidator pricingValidator,
            ArtworkStatusService artworkStatusService,
            ArtworkVisibilityPolicy visibilityPolicy,
            BidRepository bidRepository,
            SalesCommitmentPort salesCommitmentPort,
            AuditTrailPort auditTrail,
            ApplicationEventPublisher eventPublisher
    ) {
        this.auctionRepository = auctionRepository;
        this.artworkRepository = artworkRepository;
        this.currentUserPort = currentUserPort;
        this.pricingValidator = pricingValidator;
        this.artworkStatusService = artworkStatusService;
        this.visibilityPolicy = visibilityPolicy;
        this.bidRepository = bidRepository;
        this.salesCommitmentPort = salesCommitmentPort;
        this.auditTrail = auditTrail;
        this.eventPublisher = eventPublisher;
    }

    /** Cross-module query used by artwork archival to respect active auction commitments. */
    @Transactional(readOnly = true)
    public boolean hasActiveCommitment(UUID artworkId) {
        return auctionRepository.existsByArtworkIdAndStatusIn(artworkId, List.of(
                AuctionStatus.PENDING_REVIEW,
                AuctionStatus.APPROVED,
                AuctionStatus.SCHEDULED,
                AuctionStatus.ACTIVE,
                AuctionStatus.PAUSED
        ));
    }

    @Transactional(readOnly = true)
    public List<AuctionResponse> listPublicAuctions(String statusFilter) {
        Optional<AuthenticatedUserSummary> caller = currentUserPort.findCurrentUser();
        boolean isAdmin = caller.map(u -> u.hasRole("ADMIN")).orElse(false);
        List<AuctionStatus> statuses;
        if (statusFilter == null || statusFilter.isBlank()) {
            statuses = PUBLIC_AUCTION_STATUSES;
        } else {
            AuctionStatus parsed;
            try {
                parsed = AuctionStatus.valueOf(statusFilter.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_AUCTION_STATUS", "Unknown auction status filter.");
            }
            if (!PUBLIC_AUCTION_STATUSES.contains(parsed) && !isAdmin) {
                throw new DomainException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED",
                        "Administrator access is required to list non-public auctions.");
            }
            statuses = List.of(parsed);
        }
        return auctionRepository.findByStatusInOrderByStartsAtAsc(statuses).stream()
                .filter(auction -> canAccessAuctionArtwork(auction, caller))
                .map(auction -> toSafeResponse(auction, caller))
                .toList();
    }

    @Transactional(readOnly = true)
    public AuctionResponse getAuctionById(UUID auctionId) {
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND, "AUCTION_NOT_FOUND", "Auction not found."));
        Optional<AuthenticatedUserSummary> caller = currentUserPort.findCurrentUser();
        boolean publicStatus = PUBLIC_AUCTION_STATUSES.contains(auction.getStatus())
                || auction.getStatus() == AuctionStatus.APPROVED;
        boolean ownerOrAdmin = caller
                .map(u -> auction.getArtistId().equals(u.id()) || u.hasRole("ADMIN"))
                .orElse(false);
        if (!publicStatus && !ownerOrAdmin) {
            throw new DomainException(HttpStatus.NOT_FOUND, "AUCTION_NOT_FOUND", "Auction not found.");
        }
        if (!canAccessAuctionArtwork(auction, caller)) {
            throw new DomainException(HttpStatus.NOT_FOUND, "AUCTION_NOT_FOUND", "Auction not found.");
        }
        return toSafeResponse(auction, caller);
    }

    private boolean canAccessAuctionArtwork(Auction auction, Optional<AuthenticatedUserSummary> caller) {
        return artworkRepository.findById(auction.getArtworkId())
                .map(artwork -> visibilityPolicy.canView(artwork, caller))
                .orElse(false);
    }

    private AuctionResponse toSafeResponse(Auction auction, Optional<AuthenticatedUserSummary> caller) {
        boolean canSeeReserve = caller
                .map(u -> auction.getArtistId().equals(u.id()) || u.hasRole("ADMIN"))
                .orElse(false);
        if (canSeeReserve) {
            return AuctionResponse.from(auction);
        }
        return new AuctionResponse(
                auction.getId(),
                auction.getArtworkId(),
                auction.getArtistId(),
                auction.getStartingPrice(),
                null,
                auction.getBuyNowPrice(),
                auction.getBidIncrement(),
                auction.getStartsAt(),
                auction.getEndsAt(),
                auction.getStatus(),
                auction.getCreatedAt(),
                auction.getUpdatedAt()
        );
    }

    public AuctionResponse createAuction(CreateAuctionRequest request) {

        // 1. Get the authenticated user.
        AuthenticatedUserSummary user =
                currentUserPort.requireCurrentUser();

        // 2. Check temporary artist authorization.
        validateArtistAuthorization(user);

        // 3. Retrieve an artwork owned by this artist.
        Artwork artwork = artworkRepository
                .findByIdAndArtistIdForUpdate(request.artworkId(), user.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "ARTWORK_NOT_FOUND",
                        "The requested artwork was not found."
                ));

        // 4. Check whether the artwork is eligible for auction.
        validateArtworkEligibility(artwork);

        if (salesCommitmentPort.hasActiveReservation(artwork.getId())) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_RESERVED",
                    "The artwork has an active direct-sale reservation.");
        }

        if ("Sold".equals(artwork.getCommercialStatus())) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_NOT_RELISTABLE",
                    "A sold or completed auction artwork cannot be relisted.");
        }

        // 5. Prevent duplicate auction creation.
        if (auctionRepository.existsByArtworkIdAndStatusIn(artwork.getId(), List.of(
                AuctionStatus.PENDING_REVIEW,
                AuctionStatus.APPROVED,
                AuctionStatus.SCHEDULED,
                AuctionStatus.ACTIVE,
                AuctionStatus.PAUSED
        ))) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_ALREADY_EXISTS",
                    "An auction already exists for this artwork."
            );
        }

        // 6. Validate auction prices.
        pricingValidator.validate(
                request.startingPrice(),
                request.reservePrice(),
                request.buyNowPrice(),
                request.bidIncrement()
        );

        // 7. Validate the auction schedule.
        validateSchedule(request);

        // 8. Create the auction.
        Auction auction = Auction.create(
                UUID.randomUUID(),
                artwork.getId(),
                user.id(),
                request.startingPrice(),
                request.reservePrice(),
                request.buyNowPrice(),
                request.bidIncrement(),
                request.startsAt(),
                request.endsAt()
        );

        // 9. Persist and return the created auction.
        Auction savedAuction = auctionRepository.save(auction);
        artworkStatusService.transitionAuctionParticipation(artwork.getId(), AuctionParticipationStatus.PENDING_REVIEW,
                "Auction listing submitted for review.");

        return AuctionResponse.from(savedAuction);
    }

    private void validateArtistAuthorization(
            AuthenticatedUserSummary user
    ) {
        /*
         * TEMPORARY AUTHORIZATION RULE:
         * Every authenticated user with the ARTIST role is currently
         * treated as eligible.
         *
         * Replace this check when the authorization implementation
         * provides the actual artist approval status.
         */
        if (!user.hasRole("ARTIST")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "AUCTION_ARTIST_REQUIRED",
                    "Only artists can create auction listings."
            );
        }
    }

    private void validateArtworkEligibility(Artwork artwork) {

        if (artwork.getLifecycleState() != LifecycleState.PUBLISHED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ARTWORK_NOT_PUBLISHED",
                    "Only published artworks can be listed for auction."
            );
        }

        if (artwork.isModerationRestricted()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ARTWORK_MODERATION_RESTRICTED",
                    "This artwork is restricted by moderation."
            );
        }

        if (artwork.isAdministrativelyRestricted()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ARTWORK_ADMINISTRATIVELY_RESTRICTED",
                    "This artwork is restricted by an administrator."
            );
        }

        if (artwork.getVisibility() != Visibility.PUBLIC
                && artwork.getVisibility() != Visibility.UNLISTED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ARTWORK_NOT_VISIBLE",
                    "The artwork must be public or unlisted to be auctioned."
            );
        }

        if (!"Available".equals(artwork.getCommercialStatus())) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ARTWORK_NOT_AVAILABLE",
                    "The artwork is not currently available for auction."
            );
        }
    }

    private void validateSchedule(CreateAuctionRequest request) {

        Instant now = Instant.now();

        if (request.startsAt() == null || request.endsAt() == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "AUCTION_SCHEDULE_REQUIRED",
                    "Auction start and end times are required."
            );
        }

        if (request.startsAt().isBefore(now)) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "AUCTION_START_IN_PAST",
                    "The auction start time cannot be in the past."
            );
        }

        if (!request.endsAt().isAfter(request.startsAt())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_AUCTION_SCHEDULE",
                    "The auction end time must be after its start time."
            );
        }
    }

    public AuctionResponse approveAuction(UUID auctionId) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();

        validateAdminAuthorization(user);

        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "Auction was not found."
                ));

        AuctionStatus previousStatus = auction.getStatus();
        auction.approve();
        artworkStatusService.transitionAuctionParticipation(auction.getArtworkId(), AuctionParticipationStatus.APPROVED,
                "Auction listing approved.");

        auctionRepository.save(auction);
        auditTrail.record(user.id(), "AUCTION_APPROVED", "AUCTION", auctionId.toString(),
                previousStatus.name(), auction.getStatus().name(), "Auction listing approved.");

        return AuctionResponse.from(auction);
    }

    public AuctionResponse rejectAuction(UUID auctionId) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();

        validateAdminAuthorization(user);

        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "Auction was not found."
                ));

        AuctionStatus previousStatus = auction.getStatus();
        auction.reject();
        artworkStatusService.transitionAuctionParticipation(auction.getArtworkId(), AuctionParticipationStatus.REJECTED,
                "Auction listing rejected.");

        auctionRepository.save(auction);
        auditTrail.record(user.id(), "AUCTION_REJECTED", "AUCTION", auctionId.toString(),
                previousStatus.name(), auction.getStatus().name(), "Auction listing rejected.");

        return AuctionResponse.from(auction);
    }

    public AuctionResponse cancelAuction(UUID auctionId, String reason) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
                boolean owner = user.hasRole("ARTIST");
                if (!owner && !user.hasRole("ADMIN")) {
                        throw new DomainException(HttpStatus.FORBIDDEN, "AUCTION_CANCELLATION_FORBIDDEN",
                                        "Only the artist or an administrator can cancel this auction.");
                }
                return cancelAuctionAsUser(auctionId, reason, user, owner);
        }

        public AuctionResponse cancelAuctionByAdmin(UUID auctionId, String reason) {
                AuthenticatedUserSummary admin = requireAdmin();
                return cancelAuctionAsUser(auctionId, reason, admin, false);
        }

        private AuctionResponse cancelAuctionAsUser(
                        UUID auctionId,
                        String reason,
                        AuthenticatedUserSummary user,
                        boolean mayCancelAsArtist
        ) {
        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND", "Auction was not found."));
        boolean admin = user.hasRole("ADMIN");
                boolean owner = mayCancelAsArtist && auction.getArtistId().equals(user.id());
                if (!owner && !admin) {
            throw new DomainException(HttpStatus.FORBIDDEN, "AUCTION_CANCELLATION_FORBIDDEN",
                    "Only the artist or an administrator can cancel this auction.");
        }

        if (auction.getStatus() == AuctionStatus.CLOSED || auction.getStatus() == AuctionStatus.CANCELLED) {
            throw new DomainException(HttpStatus.CONFLICT, "AUCTION_CANNOT_BE_CANCELLED",
                    "A closed or cancelled auction cannot be cancelled.");
        }

        boolean hasValidBids = bidRepository.existsByAuctionIdAndStatus(
                auctionId, com.artcenter.auction.domain.BidStatus.ACTIVE);
        if (hasValidBids && !admin) {
            throw new DomainException(HttpStatus.CONFLICT, "AUCTION_HAS_VALID_BIDS",
                    "An auction with valid bids requires administrator approval to cancel.");
        }

        AuctionStatus previousStatus = auction.getStatus();
        String normalizedReason = reason == null ? null : reason.trim();
        auction.cancel(normalizedReason, user.id(), Instant.now());
        artworkStatusService.transitionAuctionFromSchedule(
                auction.getArtworkId(), AuctionParticipationStatus.CANCELLED,
                auction.getArtistId(), normalizedReason);
        auditTrail.record(user.id(), "AUCTION_CANCELLED", "AUCTION", auctionId.toString(),
                previousStatus.name(), AuctionStatus.CANCELLED.name(), normalizedReason);
        notifyAuctionParticipants(auction, "AUCTION_CANCELLED", "Auction cancelled",
                "This auction was cancelled. Accepted bid history has been retained. Reason: " + normalizedReason);
        return AuctionResponse.from(auction);
    }

    public AuctionResponse pauseAuction(UUID auctionId, String reason) {
        AuthenticatedUserSummary admin = requireAdmin();
        String normalizedReason = validateInterventionReason(reason);
        Auction auction = lockAuction(auctionId);
        AuctionStatus previous = auction.getStatus();
        auction.pause(Instant.now());
        artworkStatusService.transitionAuctionForAdmin(auction.getArtworkId(), AuctionParticipationStatus.PAUSED,
                "Auction paused: " + normalizedReason);
        auditTrail.record(admin.id(), "AUCTION_PAUSED", "AUCTION", auctionId.toString(), previous.name(),
                AuctionStatus.PAUSED.name(), normalizedReason);
        notifyAuctionParticipants(auction, "AUCTION_PAUSED", "Auction temporarily paused",
                "Bidding is temporarily paused while an operational issue is reviewed. Accepted bids remain recorded. Reason: "
                        + normalizedReason);
        return AuctionResponse.from(auction);
    }

    public AuctionResponse extendAuction(UUID auctionId, ExtendAuctionRequest request) {
        AuthenticatedUserSummary admin = requireAdmin();
        String normalizedReason = validateInterventionReason(request.reason());
                if (request.endsAt() == null) {
                        throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_AUCTION_EXTENSION",
                                        "A revised auction end time is required.");
                }
        Auction auction = lockAuction(auctionId);
        Instant previousEnd = auction.getEndsAt();
        if (auction.getStatus() == AuctionStatus.ACTIVE && !request.endsAt().isAfter(Instant.now())) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_AUCTION_EXTENSION",
                    "An active auction's revised end time must be in the future.");
        }
        auction.extend(request.endsAt());
        auditTrail.record(admin.id(), "AUCTION_EXTENDED", "AUCTION", auctionId.toString(), previousEnd.toString(),
                auction.getEndsAt().toString(), normalizedReason);
        notifyAuctionParticipants(auction, "AUCTION_EXTENDED", "Auction closing time extended",
                "The auction closing time was extended to " + auction.getEndsAt() + ". Reason: " + normalizedReason);
        return AuctionResponse.from(auction);
    }

    public AuctionResponse recoverAuction(UUID auctionId, String reason) {
        AuthenticatedUserSummary admin = requireAdmin();
        String normalizedReason = validateInterventionReason(reason);
        Auction auction = lockAuction(auctionId);
        AuctionStatus priorStatus = auction.getPausedFromStatus();
        AuctionStatus recoveredStatus = auction.recover(Instant.now());
        artworkStatusService.transitionAuctionForAdmin(auction.getArtworkId(),
                AuctionParticipationStatus.valueOf(recoveredStatus.name()), "Auction recovered: " + normalizedReason);
        auditTrail.record(admin.id(), "AUCTION_RECOVERED", "AUCTION", auctionId.toString(), AuctionStatus.PAUSED.name(),
                recoveredStatus.name(), normalizedReason + " (recovered from " + priorStatus + ")");
        notifyAuctionParticipants(auction, "AUCTION_RECOVERED", "Auction resumed",
                "The auction has resumed. Its schedule was shifted to account for the paused interval. Reason: "
                        + normalizedReason);
        return AuctionResponse.from(auction);
    }

    private AuthenticatedUserSummary requireAdmin() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        validateAdminAuthorization(user);
        return user;
    }

    private Auction lockAuction(UUID auctionId) {
        return auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND", "Auction was not found."));
    }

    private String validateInterventionReason(String reason) {
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "AUCTION_INTERVENTION_REASON_REQUIRED",
                    "A reason of up to 500 characters is required for an auction intervention.");
        }
        return reason.trim();
    }

    private void notifyAuctionParticipants(Auction auction, String eventType, String title, String body) {
        Set<UUID> recipients = new LinkedHashSet<>();
                String interventionId = UUID.randomUUID().toString();
        recipients.add(auction.getArtistId());
        bidRepository.findAllByAuctionIdOrderByCreatedAtDescIdDesc(auction.getId()).stream()
                .map(com.artcenter.auction.domain.Bid::getBidderId)
                .forEach(recipients::add);
        for (UUID recipientId : recipients) {
            eventPublisher.publishEvent(new PlatformNotificationEvent(
                    NotificationCategory.AUCTIONS,
                    recipientId,
                    title,
                    body,
                    eventType,
                    auction.getId() + ":" + interventionId + ":" + recipientId + ":" + eventType,
                    Instant.now()
            ));
        }
    }

    private void validateAdminAuthorization(AuthenticatedUserSummary user) {
        if (!user.hasRole("ADMIN")) {
                throw new DomainException(
                        HttpStatus.FORBIDDEN,
                        "AUCTION_ADMIN_REQUIRED",
                        "Only administrators can review auctions."
                );
        }
    }


    public AuctionResponse updateAuctionPricing(
        UUID auctionId,
        UpdateAuctionPricingRequest request
    )  {
        // 1. Get the authenticated user.
        AuthenticatedUserSummary user =
                currentUserPort.requireCurrentUser();

        // 2. Check artist authorization.
        validateArtistAuthorization(user);

        // 3. Find an auction belonging to this artist.
        Auction auction = auctionRepository
                .findByIdAndArtistId(auctionId, user.id())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "The requested auction was not found."
                ));

        // 4. Reuse the centralized pricing validation.
        pricingValidator.validate(
                request.startingPrice(),
                request.reservePrice(),
                request.buyNowPrice(),
                request.bidIncrement()
        );

        // 5. Apply the pricing changes.
        // The entity enforces which auction states can be modified.
        auction.updatePricing(
                request.startingPrice(),
                request.reservePrice(),
                request.buyNowPrice(),
                request.bidIncrement()
        );

        // 6. Persist and return the updated auction.
        Auction savedAuction = auctionRepository.save(auction);

        return AuctionResponse.from(savedAuction);
    }

    /** Returns true only while the referenced auction can still receive submissions. */
    @Transactional(readOnly = true)
    public boolean isEligibleSubmissionTarget(UUID auctionId) {
        return auctionRepository.findById(auctionId)
                .map(auction -> auction.getStatus() == com.artcenter.auction.domain.AuctionStatus.APPROVED
                        || auction.getStatus() == com.artcenter.auction.domain.AuctionStatus.SCHEDULED
                        || auction.getStatus() == com.artcenter.auction.domain.AuctionStatus.ACTIVE)
                .orElse(false);
    }
}
