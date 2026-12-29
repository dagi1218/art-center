package com.artcenter.auction.domain;

import com.artcenter.common.exception.DomainException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auctions")
public class Auction {

    @Id
    private UUID id;

    @Column(name = "artwork_id", nullable = false)
    private UUID artworkId;

    @Column(name = "artist_id", nullable = false)
    private UUID artistId;

    @Column(name = "starting_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal startingPrice;

    @Column(name = "reserve_price", precision = 14, scale = 2)
    private BigDecimal reservePrice;

    @Column(name = "buy_now_price", precision = 14, scale = 2)
    private BigDecimal buyNowPrice;

    @Column(name = "bid_increment", nullable = false, precision = 14, scale = 2)
    private BigDecimal bidIncrement;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AuctionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", length = 32)
    private AuctionOutcome outcome;

    @Column(name = "winner_id")
    private UUID winnerId;

    @Column(name = "winning_bid_id")
    private UUID winningBidId;

    @Column(name = "winning_amount", precision = 14, scale = 2)
    private BigDecimal winningAmount;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_status_before_cancellation", length = 32)
    private AuctionStatus moderationStatusBeforeCancellation;

    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_artwork_status_before_cancellation", length = 32)
    private com.artcenter.artwork.domain.AuctionParticipationStatus moderationArtworkStatusBeforeCancellation;

    @Enumerated(EnumType.STRING)
    @Column(name = "paused_from_status", length = 32)
    private AuctionStatus pausedFromStatus;

    @Column(name = "paused_at")
    private Instant pausedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Auction() {
    }

    private Auction(
            UUID id,
            UUID artworkId,
            UUID artistId,
            BigDecimal startingPrice,
            BigDecimal reservePrice,
            BigDecimal buyNowPrice,
            BigDecimal bidIncrement,
            Instant startsAt,
            Instant endsAt
    ) {
        this.id = id;
        this.artworkId = artworkId;
        this.artistId = artistId;
        this.startingPrice = startingPrice;
        this.reservePrice = reservePrice;
        this.buyNowPrice = buyNowPrice;
        this.bidIncrement = bidIncrement;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.status = AuctionStatus.PENDING_REVIEW;
    }

    public static Auction create(
            UUID id,
            UUID artworkId,
            UUID artistId,
            BigDecimal startingPrice,
            BigDecimal reservePrice,
            BigDecimal buyNowPrice,
            BigDecimal bidIncrement,
            Instant startsAt,
            Instant endsAt
    ) {
        return new Auction(
                id,
                artworkId,
                artistId,
                startingPrice,
                reservePrice,
                buyNowPrice,
                bidIncrement,
                startsAt,
                endsAt
        );
    }

    public void updatePricing(
            BigDecimal startingPrice,
            BigDecimal reservePrice,
            BigDecimal buyNowPrice,
            BigDecimal bidIncrement
    ) {
        if (status != AuctionStatus.PENDING_REVIEW
                && status != AuctionStatus.REJECTED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_PRICING_LOCKED",
                    "Pricing can only be modified while an auction is pending review or rejected."
            );
        }

        this.startingPrice = startingPrice;
        this.reservePrice = reservePrice;
        this.buyNowPrice = buyNowPrice;
        this.bidIncrement = bidIncrement;
    }

    public void approve() {
        if (this.status != AuctionStatus.PENDING_REVIEW) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_NOT_PENDING_REVIEW",
                    "Only auctions pending review can be approved."
            );
        }

        this.status = AuctionStatus.APPROVED;
    }

    public void reject() {
        if (this.status != AuctionStatus.PENDING_REVIEW) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_NOT_PENDING_REVIEW",
                    "Only auctions pending review can be rejected."
            );
        }

        this.status = AuctionStatus.REJECTED;
    }


    public void schedule() {
        if (this.status != AuctionStatus.APPROVED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_NOT_APPROVED",
                    "Only approved auctions can be scheduled."
            );
        }

        this.status = AuctionStatus.SCHEDULED;
    }

    public void activate() {
        if (this.status != AuctionStatus.APPROVED
                && this.status != AuctionStatus.SCHEDULED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_NOT_READY_TO_ACTIVATE",
                    "Only approved or scheduled auctions can be activated."
            );
        }

        this.status = AuctionStatus.ACTIVE;
    }

        public void closeWithWinningBid(
            UUID winnerId,
            UUID winningBidId,
            BigDecimal winningAmount,
            Instant closedAt
    ) {
        ensureCanClose();

        if (winnerId == null || winningBidId == null
                || winningAmount == null || closedAt == null) {
            throw new IllegalArgumentException(
                    "Winning bid details must not be null."
            );
        }

        this.winnerId = winnerId;
        this.winningBidId = winningBidId;
        this.winningAmount = winningAmount;
        this.outcome = AuctionOutcome.BID_WON;
        this.closedAt = closedAt;
        this.status = AuctionStatus.CLOSED;
    }

    public void closeWithoutWinner(Instant closedAt) {
        ensureCanClose();

        if (closedAt == null) {
            throw new IllegalArgumentException("closedAt must not be null.");
        }

        this.outcome = AuctionOutcome.NO_WINNER;
        this.closedAt = closedAt;
        this.status = AuctionStatus.CLOSED;
    }

    public void closeWithBuyNow(
            UUID buyerId,
            BigDecimal amount,
            Instant closedAt
    ) {
        ensureCanBuyNow();

        if (buyerId == null || amount == null || closedAt == null) {
            throw new IllegalArgumentException(
                    "Buy-now details must not be null."
            );
        }

        this.winnerId = buyerId;
        this.winningAmount = amount;
        this.outcome = AuctionOutcome.BUY_NOW;
        this.closedAt = closedAt;
        this.status = AuctionStatus.CLOSED;
    }

    public void cancelForModeration() {
        cancel("Cancelled following moderation review.", null, Instant.now());
    }

    public AuctionStatus cancelForModeration(
            String reason,
            Instant cancelledAt,
            com.artcenter.artwork.domain.AuctionParticipationStatus previousArtworkStatus
    ) {
        AuctionStatus previousStatus = status;
        cancel(reason, null, cancelledAt);
        moderationStatusBeforeCancellation = previousStatus;
        moderationArtworkStatusBeforeCancellation = previousArtworkStatus;
        return previousStatus;
    }

    public AuctionStatus restoreAfterModerationAppeal() {
        if (status != AuctionStatus.CANCELLED || cancelledBy != null
            || moderationStatusBeforeCancellation == null
            || moderationArtworkStatusBeforeCancellation == null) {
            throw new IllegalStateException("Auction has no restorable moderation cancellation.");
        }
        status = moderationStatusBeforeCancellation;
        moderationStatusBeforeCancellation = null;
        moderationArtworkStatusBeforeCancellation = null;
        cancelledAt = null;
        cancellationReason = null;
        return status;
    }

    public com.artcenter.artwork.domain.AuctionParticipationStatus getModerationArtworkStatusBeforeCancellation() {
        return moderationArtworkStatusBeforeCancellation;
    }

    public void cancel(String reason, UUID actorId, Instant cancelledAt) {
        if (status == AuctionStatus.CLOSED || status == AuctionStatus.CANCELLED) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_CANNOT_BE_CANCELLED",
                    "A closed or cancelled auction cannot be cancelled."
            );
        }
        if (reason == null || reason.isBlank() || cancelledAt == null) {
            throw new IllegalArgumentException("Cancellation reason and timestamp are required.");
        }
        this.cancelledAt = cancelledAt;
        this.cancelledBy = actorId;
        this.cancellationReason = reason.trim();
        this.pausedFromStatus = null;
        this.pausedAt = null;
        this.status = AuctionStatus.CANCELLED;
    }

    public AuctionStatus pause(Instant pausedAt) {
        if (status != AuctionStatus.APPROVED && status != AuctionStatus.SCHEDULED
                && status != AuctionStatus.ACTIVE) {
            throw new DomainException(HttpStatus.CONFLICT, "AUCTION_CANNOT_BE_PAUSED",
                    "Only approved, scheduled, or active auctions can be paused.");
        }
        if (pausedAt == null) {
            throw new IllegalArgumentException("pausedAt must not be null.");
        }
        pausedFromStatus = status;
        this.pausedAt = pausedAt;
        status = AuctionStatus.PAUSED;
        return pausedFromStatus;
    }

    public AuctionStatus recover(Instant recoveredAt) {
        if (status != AuctionStatus.PAUSED || pausedFromStatus == null || pausedAt == null) {
            throw new DomainException(HttpStatus.CONFLICT, "AUCTION_NOT_PAUSED",
                    "Only a paused auction can be recovered.");
        }
        if (recoveredAt == null || recoveredAt.isBefore(pausedAt)) {
            throw new IllegalArgumentException("recoveredAt must be on or after pausedAt.");
        }
        java.time.Duration pauseDuration = java.time.Duration.between(pausedAt, recoveredAt);
        Instant recoveredStartsAt = startsAt.plus(pauseDuration);
        Instant recoveredEndsAt = endsAt.plus(pauseDuration);
        if (pausedFromStatus == AuctionStatus.ACTIVE && !recoveredEndsAt.isAfter(recoveredAt)) {
            throw new DomainException(HttpStatus.CONFLICT, "AUCTION_RECOVERY_REQUIRES_EXTENSION",
                "The auction's closing time elapsed during the intervention. Extend it before recovery.");
        }
        startsAt = recoveredStartsAt;
        endsAt = recoveredEndsAt;
        status = pausedFromStatus;
        pausedFromStatus = null;
        pausedAt = null;
        return status;
    }

    public void extend(Instant newEndsAt) {
        if (status != AuctionStatus.SCHEDULED && status != AuctionStatus.ACTIVE && status != AuctionStatus.PAUSED) {
            throw new DomainException(HttpStatus.CONFLICT, "AUCTION_CANNOT_BE_EXTENDED",
                "Only scheduled, active, or paused auctions can be extended.");
        }
        if (newEndsAt == null || !newEndsAt.isAfter(endsAt)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_AUCTION_EXTENSION",
                    "The revised end time must be later than the current end time.");
        }
        endsAt = newEndsAt;
    }
        private void ensureCanBuyNow() {
        if (this.status != AuctionStatus.ACTIVE) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_NOT_AVAILABLE_FOR_BUY_NOW",
                    "Buy-now is only available for active auctions."
            );
        }

        if (this.outcome != null || this.closedAt != null) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_ALREADY_FINALIZED",
                    "The auction already has a recorded outcome."
            );
        }
    }

    private void ensureCanClose() {
        if (this.status != AuctionStatus.ACTIVE) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_NOT_ACTIVE",
                    "Only active auctions can be closed."
            );
        }

        if (this.outcome != null || this.closedAt != null) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "AUCTION_ALREADY_FINALIZED",
                    "The auction already has a recorded outcome."
            );
        }
    }


    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getArtworkId() {
        return artworkId;
    }

    public UUID getArtistId() {
        return artistId;
    }

    public BigDecimal getStartingPrice() {
        return startingPrice;
    }

    public BigDecimal getReservePrice() {
        return reservePrice;
    }

    public BigDecimal getBuyNowPrice() {
        return buyNowPrice;
    }

    public BigDecimal getBidIncrement() {
        return bidIncrement;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public AuctionStatus getStatus() {
        return status;
    }

        public AuctionOutcome getOutcome() {
        return outcome;
    }

    public UUID getWinnerId() {
        return winnerId;
    }

    public UUID getWinningBidId() {
        return winningBidId;
    }

    public BigDecimal getWinningAmount() {
        return winningAmount;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public Instant getCancelledAt() { return cancelledAt; }

    public UUID getCancelledBy() { return cancelledBy; }

    public String getCancellationReason() { return cancellationReason; }

    public AuctionStatus getPausedFromStatus() { return pausedFromStatus; }

    public Instant getPausedAt() { return pausedAt; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
