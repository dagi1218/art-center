
package com.artcenter.auction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import com.artcenter.common.exception.DomainException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auction_bids")
public class Bid {

    @Id
    private UUID id;

    @Column(name = "auction_id", nullable = false)
    private UUID auctionId;

    @Column(name = "bidder_id", nullable = false)
    private UUID bidderId;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BidStatus status;

    protected Bid() {
    }

    private Bid(
            UUID id,
            UUID auctionId,
            UUID bidderId,
            BigDecimal amount
    ) {
        this.id = id;
        this.auctionId = auctionId;
        this.bidderId = bidderId;
        this.amount = amount;
        this.status = BidStatus.ACTIVE;
    }

    public static Bid create(
            UUID auctionId,
            UUID bidderId,
            BigDecimal amount
    ) {
        return new Bid(
                UUID.randomUUID(),
                auctionId,
                bidderId,
                amount
        );
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void withdraw() {
        if (this.status != BidStatus.ACTIVE) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "BID_ALREADY_WITHDRAWN",
                    "This bid has already been withdrawn."
            );
        }

        this.status = BidStatus.WITHDRAWN;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAuctionId() {
        return auctionId;
    }

    public UUID getBidderId() {
        return bidderId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BidStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
