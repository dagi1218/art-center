package com.artcenter.auction.domain;

import com.artcenter.common.exception.DomainException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auction_sale_offers")
public class AuctionSaleOffer {

    @Id
    private UUID id;

    @Column(name = "auction_id", nullable = false, updatable = false)
    private UUID auctionId;

    @Column(name = "bid_id", nullable = false, updatable = false)
    private UUID bidId;

    @Column(name = "bidder_id", nullable = false, updatable = false)
    private UUID bidderId;

    @Column(name = "bid_amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal bidAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AuctionOfferStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_report_status", nullable = false, length = 32)
    private AuctionPaymentReportStatus paymentReportStatus;

    @Column(name = "response_deadline_at", nullable = false, updatable = false)
    private Instant responseDeadlineAt;

    @Column(name = "payment_report_deadline_at")
    private Instant paymentReportDeadlineAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "payment_reported_at")
    private Instant paymentReportedAt;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    protected AuctionSaleOffer() {
    }

    private AuctionSaleOffer(
            UUID id,
            UUID auctionId,
            UUID bidId,
            UUID bidderId,
            BigDecimal bidAmount,
            Instant responseDeadlineAt
    ) {
        this.id = id;
        this.auctionId = auctionId;
        this.bidId = bidId;
        this.bidderId = bidderId;
        this.bidAmount = bidAmount;
        this.responseDeadlineAt = responseDeadlineAt;
        this.status = AuctionOfferStatus.PENDING_RESPONSE;
        this.paymentReportStatus = AuctionPaymentReportStatus.NOT_REPORTED;
    }

    public static AuctionSaleOffer create(Bid bid, Instant responseDeadlineAt) {
        return new AuctionSaleOffer(
                UUID.randomUUID(), bid.getAuctionId(), bid.getId(), bid.getBidderId(),
                bid.getAmount(), responseDeadlineAt
        );
    }

    public void accept(Instant now, Instant paymentReportDeadlineAt) {
        requireStatus(AuctionOfferStatus.PENDING_RESPONSE, "Only a pending offer can be accepted.");
        if (!now.isBefore(responseDeadlineAt)) {
            throw conflict("AUCTION_OFFER_DEADLINE_PASSED", "The offer response deadline has passed.");
        }
        this.status = AuctionOfferStatus.AWAITING_PAYMENT_REPORT;
        this.respondedAt = now;
        this.paymentReportDeadlineAt = paymentReportDeadlineAt;
    }

    public void decline(Instant now) {
        requireStatus(AuctionOfferStatus.PENDING_RESPONSE, "Only a pending offer can be declined.");
        if (!now.isBefore(responseDeadlineAt)) {
            throw conflict("AUCTION_OFFER_DEADLINE_PASSED", "The offer response deadline has passed.");
        }
        this.status = AuctionOfferStatus.DECLINED;
        this.respondedAt = now;
    }

    public void missResponseDeadline() {
        requireStatus(AuctionOfferStatus.PENDING_RESPONSE, "The offer is not awaiting a response.");
        this.status = AuctionOfferStatus.RESPONSE_DEADLINE_MISSED;
    }

    public void reportPayment(boolean paid, Instant now) {
        requireStatus(AuctionOfferStatus.AWAITING_PAYMENT_REPORT,
                "Payment can only be reported after accepting the offer.");
        if (paymentReportDeadlineAt == null || !now.isBefore(paymentReportDeadlineAt)) {
            throw conflict("AUCTION_PAYMENT_DEADLINE_PASSED", "The payment-reporting deadline has passed.");
        }
        this.paymentReportStatus = paid
                ? AuctionPaymentReportStatus.REPORTED_PAID
                : AuctionPaymentReportStatus.REPORTED_NOT_PAID;
        this.status = AuctionOfferStatus.PAYMENT_REPORTED;
        this.paymentReportedAt = now;
    }

    public void missPaymentReportDeadline() {
        requireStatus(AuctionOfferStatus.AWAITING_PAYMENT_REPORT,
                "The offer is not awaiting a payment report.");
        this.paymentReportStatus = AuctionPaymentReportStatus.DEADLINE_MISSED;
        this.status = AuctionOfferStatus.PAYMENT_DEADLINE_MISSED;
    }

    public void reportOutcome(AuctionOfferStatus outcome, String reason) {
        if (status != AuctionOfferStatus.AWAITING_PAYMENT_REPORT
                && status != AuctionOfferStatus.PAYMENT_REPORTED
                && status != AuctionOfferStatus.PAYMENT_DEADLINE_MISSED) {
            throw conflict("AUCTION_OFFER_NOT_REPORTABLE", "This offer does not have a reportable transaction.");
        }
        if (outcome != AuctionOfferStatus.FAILED && outcome != AuctionOfferStatus.CANCELLED) {
            throw new IllegalArgumentException("Outcome must be FAILED or CANCELLED.");
        }
        this.status = outcome;
        this.failureReason = reason;
    }

    private void requireStatus(AuctionOfferStatus expected, String message) {
        if (status != expected) {
            throw conflict("AUCTION_OFFER_STATE_CONFLICT", message);
        }
    }

    private DomainException conflict(String code, String message) {
        return new DomainException(HttpStatus.CONFLICT, code, message);
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public UUID getAuctionId() { return auctionId; }
    public UUID getBidId() { return bidId; }
    public UUID getBidderId() { return bidderId; }
    public BigDecimal getBidAmount() { return bidAmount; }
    public AuctionOfferStatus getStatus() { return status; }
    public AuctionPaymentReportStatus getPaymentReportStatus() { return paymentReportStatus; }
    public Instant getResponseDeadlineAt() { return responseDeadlineAt; }
    public Instant getPaymentReportDeadlineAt() { return paymentReportDeadlineAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getRespondedAt() { return respondedAt; }
    public Instant getPaymentReportedAt() { return paymentReportedAt; }
    public String getFailureReason() { return failureReason; }
}