
package com.artcenter.auction.application;

import com.artcenter.auction.api.BidResponse;
import com.artcenter.auction.api.PlaceBidRequest;
import com.artcenter.auction.api.PublicBidResponse;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.domain.Bid;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.artwork.application.ArtworkVisibilityPolicy;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.idempotency.application.IdempotencyResult;
import com.artcenter.common.idempotency.application.IdempotencyService;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;

import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.List;

@Service
public class BidService {

    private static final String OPERATION = "PLACE_BID";

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final ArtworkRepository artworkRepository;
    private final CurrentUserPort currentUserPort;
    private final BidEligibilityValidator eligibilityValidator;
    private final IdempotencyService idempotencyService;
    private final ArtworkVisibilityPolicy visibilityPolicy;
    private final ApplicationEventPublisher eventPublisher;

    public BidService(
            AuctionRepository auctionRepository,
            BidRepository bidRepository,
            ArtworkRepository artworkRepository,
            CurrentUserPort currentUserPort,
            BidEligibilityValidator eligibilityValidator,
            IdempotencyService idempotencyService,
            ArtworkVisibilityPolicy visibilityPolicy,
            ApplicationEventPublisher eventPublisher
    ) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.artworkRepository = artworkRepository;
        this.currentUserPort = currentUserPort;
        this.eligibilityValidator = eligibilityValidator;
        this.idempotencyService = idempotencyService;
        this.visibilityPolicy = visibilityPolicy;
        this.eventPublisher = eventPublisher;
    }

    public IdempotencyResult<BidResponse> placeBid(
            UUID auctionId,
            PlaceBidRequest request,
            UUID idempotencyKey
    ) {
        AuthenticatedUserSummary bidder =
                currentUserPort.requireCurrentUser();

        IdempotencyResult<BidResponse> result = idempotencyService.execute(
                bidder.id(),
                OPERATION,
                idempotencyKey,
                new BidRequestFingerprint(auctionId, request.amount()),
                201,
                BidResponse.class,
                () -> placeBidWithinTransaction(auctionId, request, bidder)
        );

        BidResponse original = result.body();

        BidResponse response = new BidResponse(
                original.id(),
                original.auctionId(),
                original.amount(),
                original.createdAt(),
                result.replayed()
        );

        return new IdempotencyResult<>(
                result.status(),
                response,
                result.replayed()
        );
    }

    @Transactional
    public void withdrawBid(UUID auctionId, UUID bidId) {
        AuthenticatedUserSummary bidder = currentUserPort.requireCurrentUser();

        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "Auction not found."
                ));

        Instant now = Instant.now();

        if (auction.getStatus() != AuctionStatus.ACTIVE
                || !now.isBefore(auction.getEndsAt())) {
        throw new DomainException(
                HttpStatus.CONFLICT,
                "AUCTION_CLOSED",
                "Bids cannot be withdrawn after the auction has closed."
        );
        }

        Bid bid = bidRepository.findById(bidId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "BID_NOT_FOUND",
                        "Bid not found."
                ));

        if (!bid.getAuctionId().equals(auctionId)) {
        throw new DomainException(
                HttpStatus.NOT_FOUND,
                "BID_NOT_FOUND",
                "Bid not found."
        );
        }

        if (!bid.getBidderId().equals(bidder.id())) {
        throw new DomainException(
                HttpStatus.FORBIDDEN,
                "BID_WITHDRAWAL_FORBIDDEN",
                "You can only withdraw your own bids."
        );
        }

        bid.withdraw();
        }

    private BidResponse placeBidWithinTransaction(
            UUID auctionId,
            PlaceBidRequest request,
            AuthenticatedUserSummary bidder
    ) {
        eligibilityValidator.validate(bidder);

        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "The requested auction could not be found."
                ));

        Instant now = Instant.now();

        if (auction.getStatus() != AuctionStatus.ACTIVE
                || now.isBefore(auction.getStartsAt())
                || !now.isBefore(auction.getEndsAt())) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_NOT_ACTIVE",
                    "Bids can only be placed on active auctions."
            );
        }

        boolean artworkAccessible = artworkRepository.findById(auction.getArtworkId())
                .map(visibilityPolicy::isDirectlyAccessible)
                .orElse(false);
        if (!artworkAccessible) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "AUCTION_NOT_FOUND",
                    "Auction not found."
            );
        }

        Bid previousHighestBid = bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                )
                .orElse(null);
        BigDecimal minimumBid = previousHighestBid == null
                ? auction.getStartingPrice()
                : previousHighestBid.getAmount().add(auction.getBidIncrement());

        if (request.amount().compareTo(minimumBid) < 0) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "BID_BELOW_MINIMUM",
                    "The minimum acceptable bid is " + minimumBid + "."
            );
        }

        Bid bid = Bid.create(
                auctionId,
                bidder.id(),
                request.amount()
        );

        Bid savedBid = bidRepository.save(bid);
        if (previousHighestBid != null
                && !previousHighestBid.getBidderId().equals(bidder.id())) {
            AuctionLifecycleEvents.publish(eventPublisher, auctionId,
                    com.artcenter.communication.application.LifecycleNotificationType.AUCTION_OUTBID,
                    "outbid:" + savedBid.getId(), previousHighestBid.getBidderId(), null);
        }

        return new BidResponse(
                savedBid.getId(),
                savedBid.getAuctionId(),
                savedBid.getAmount(),
                savedBid.getCreatedAt(),
                false
        );
    }

    private record BidRequestFingerprint(
            UUID auctionId,
            BigDecimal amount
    ) {
    }
    
    public List<PublicBidResponse> getPublicBidHistory(UUID auctionId) {

        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "Auction not found."
                ));
        boolean artworkVisible = artworkRepository.findById(auction.getArtworkId())
                .map(artwork -> visibilityPolicy.canView(artwork, currentUserPort.findCurrentUser()))
                .orElse(false);
        if (!artworkVisible) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "AUCTION_NOT_FOUND",
                    "Auction not found."
            );
        }

        return bidRepository
                .findAllByAuctionIdOrderByCreatedAtDescIdDesc(auctionId)
                .stream()
                .map(bid -> new PublicBidResponse(
                        bid.getId(),
                        bid.getAmount(),
                        bid.getCreatedAt(),
                        bid.getStatus()
                ))
                .toList();
    }
}
