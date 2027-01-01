
package com.artcenter.auction.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.auction.api.BuyNowResponse;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionOutcome;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.idempotency.application.IdempotencyResult;
import com.artcenter.common.idempotency.application.IdempotencyService;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class BuyNowService {

    private static final String OPERATION = "BUY_NOW";

    private final AuctionRepository auctionRepository;
    private final ArtworkRepository artworkRepository;
    private final CurrentUserPort currentUserPort;
    private final BidEligibilityValidator eligibilityValidator;
    private final IdempotencyService idempotencyService;
    private final ApplicationEventPublisher eventPublisher;

    public BuyNowService(
            AuctionRepository auctionRepository,
            ArtworkRepository artworkRepository,
            CurrentUserPort currentUserPort,
            BidEligibilityValidator eligibilityValidator,
            IdempotencyService idempotencyService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.auctionRepository = auctionRepository;
        this.artworkRepository = artworkRepository;
        this.currentUserPort = currentUserPort;
        this.eligibilityValidator = eligibilityValidator;
        this.idempotencyService = idempotencyService;
        this.eventPublisher = eventPublisher;
    }

    public IdempotencyResult<BuyNowResponse> buyNow(
            UUID auctionId,
            UUID idempotencyKey
    ) {
        AuthenticatedUserSummary buyer =
                currentUserPort.requireCurrentUser();

        IdempotencyResult<BuyNowResponse> result =
                idempotencyService.execute(
                        buyer.id(),
                        OPERATION,
                        idempotencyKey,
                        new BuyNowRequestFingerprint(auctionId),
                        200,
                        BuyNowResponse.class,
                        () -> buyNowWithinTransaction(auctionId, buyer)
                );

        BuyNowResponse original = result.body();

        BuyNowResponse response = new BuyNowResponse(
                original.auctionId(),
                original.artworkId(),
                original.buyerId(),
                original.amount(),
                original.outcome(),
                original.closedAt(),
                result.replayed()
        );

        return new IdempotencyResult<>(
                result.status(),
                response,
                result.replayed()
        );
    }

    private BuyNowResponse buyNowWithinTransaction(
            UUID auctionId,
            AuthenticatedUserSummary buyer
    ) {
        eligibilityValidator.validate(buyer);

        // Always lock the auction before locking its artwork.
        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "AUCTION_NOT_FOUND",
                        "Auction not found."
                ));

        Instant now = Instant.now();

        if (auction.getStatus() != AuctionStatus.ACTIVE) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_NOT_AVAILABLE_FOR_BUY_NOW",
                    "Buy-now is only available for active auctions."
            );
        }

        if (!now.isBefore(auction.getEndsAt())) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_ENDED",
                    "Buy-now is no longer available because the auction has ended."
            );
        }

        if (auction.getBuyNowPrice() == null) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "BUY_NOW_NOT_ENABLED",
                    "This auction does not have a buy-now option."
            );
        }

        

        Artwork artwork = artworkRepository.findByIdForUpdate(
                auction.getArtworkId()
        ).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND,
                "ARTWORK_NOT_FOUND",
                "The artwork associated with this auction could not be found."
        ));

        if (artwork.isModerationRestricted()
                || artwork.isAdministrativelyRestricted()
                || artwork.getLifecycleState() != LifecycleState.PUBLISHED
                || (artwork.getVisibility() != Visibility.PUBLIC
                && artwork.getVisibility() != Visibility.UNLISTED)) {
             throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ARTWORK_NOT_ELIGIBLE",
                    "This artwork is no longer eligible for purchase."
                        );
        }

        artwork.reserveForBuyNow();

        auction.closeWithBuyNow(
                buyer.id(),
                auction.getBuyNowPrice(),
                now
        );
        AuctionLifecycleEvents.publish(eventPublisher, auction.getId(),
                com.artcenter.communication.application.LifecycleNotificationType.AUCTION_CLOSED,
                "closed", null, null);

        return new BuyNowResponse(
                auction.getId(),
                artwork.getId(),
                buyer.id(),
                auction.getBuyNowPrice(),
                AuctionOutcome.BUY_NOW,
                now,
                false
        );
    }

    private record BuyNowRequestFingerprint(UUID auctionId) {
    }
}
