package com.artcenter.auction.application;

import com.artcenter.auction.api.AuctionResponse;
import com.artcenter.auction.api.CreateAuctionRequest;
import com.artcenter.auction.api.UpdateAuctionPricingRequest;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.domain.AuctionParticipationStatus;
import com.artcenter.artwork.application.ArtworkStatusService;
import com.artcenter.artwork.application.ArtworkVisibilityPolicy;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.AuthenticatedUserSummary;

import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class AuctionService {

    private static final List<AuctionStatus> PUBLIC_AUCTION_STATUSES = List.of(
            AuctionStatus.SCHEDULED,
            AuctionStatus.ACTIVE,
            AuctionStatus.CLOSED
    );

    private final AuctionRepository auctionRepository;
    private final ArtworkRepository artworkRepository;
    private final CurrentUserPort currentUserPort;
    private final AuctionPricingValidator pricingValidator;
    private final ArtworkStatusService artworkStatusService;
    private final ArtworkVisibilityPolicy visibilityPolicy;
    private final ApplicationEventPublisher eventPublisher;

    public AuctionService(
            AuctionRepository auctionRepository,
            ArtworkRepository artworkRepository,
            CurrentUserPort currentUserPort,
            AuctionPricingValidator pricingValidator,
            ArtworkStatusService artworkStatusService,
            ArtworkVisibilityPolicy visibilityPolicy,
            ApplicationEventPublisher eventPublisher
    ) {
        this.auctionRepository = auctionRepository;
        this.artworkRepository = artworkRepository;
        this.currentUserPort = currentUserPort;
        this.pricingValidator = pricingValidator;
        this.artworkStatusService = artworkStatusService;
        this.visibilityPolicy = visibilityPolicy;
        this.eventPublisher = eventPublisher;
    }

    /** Cross-module query used by artwork archival to respect active auction commitments. */
    @Transactional(readOnly = true)
    public boolean hasActiveCommitment(UUID artworkId) {
        return auctionRepository.findByArtworkId(artworkId)
                .map(auction -> auction.getStatus() == AuctionStatus.PENDING_REVIEW
                        || auction.getStatus() == AuctionStatus.APPROVED
                        || auction.getStatus() == AuctionStatus.SCHEDULED
                        || auction.getStatus() == AuctionStatus.ACTIVE)
                .orElse(false);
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

        // 5. Prevent duplicate auction creation.
        if (auctionRepository.existsByArtworkId(artwork.getId())) {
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
        AuctionLifecycleEvents.publish(eventPublisher, savedAuction.getId(),
                com.artcenter.communication.application.LifecycleNotificationType.AUCTION_CREATED,
                "created", null, null);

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

        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "Auction was not found."
                ));

        auction.approve();
        artworkStatusService.transitionAuctionParticipation(auction.getArtworkId(), AuctionParticipationStatus.APPROVED,
                "Auction listing approved.");

        auctionRepository.save(auction);

        return AuctionResponse.from(auction);
    }

    public AuctionResponse rejectAuction(UUID auctionId) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();

        validateAdminAuthorization(user);

        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "Auction was not found."
                ));

        auction.reject();
        artworkStatusService.transitionAuctionParticipation(auction.getArtworkId(), AuctionParticipationStatus.REJECTED,
                "Auction listing rejected.");

        auctionRepository.save(auction);

        return AuctionResponse.from(auction);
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
