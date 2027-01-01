package com.artcenter.sales.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "commission_requests")
public class CommissionRequest {

    @Id
    private UUID id;

    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;

    @Column(name = "artist_id", nullable = false)
    private UUID artistId;

    @Column(nullable = false, length = 2000)
    private String brief;

    @Column(name = "budget_etb", nullable = false, precision = 14, scale = 2)
    private BigDecimal budgetEtb;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private CommissionStatus status;

    @Column(name = "proposed_price_etb", precision = 14, scale = 2)
    private BigDecimal proposedPriceEtb;

    @Column(name = "progress_note", length = 1000)
    private String progressNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 40)
    private CommissionStatus previousStatus;

    @Column(name = "cancellation_requested_by")
    private UUID cancellationRequestedBy;

    @Column(name = "cancellation_reason", length = 1000)
    private String cancellationReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CommissionRequest() {
    }

    private CommissionRequest(
            UUID id,
            UUID buyerId,
            UUID artistId,
            String brief,
            BigDecimal budgetEtb,
            LocalDate targetDate
    ) {
        this.id = id;
        this.buyerId = buyerId;
        this.artistId = artistId;
        this.brief = brief;
        this.budgetEtb = budgetEtb;
        this.targetDate = targetDate;
        this.status = CommissionStatus.REQUESTED;
    }

    public static CommissionRequest create(
            UUID id,
            UUID buyerId,
            UUID artistId,
            String brief,
            BigDecimal budgetEtb,
            LocalDate targetDate
    ) {
        return new CommissionRequest(
                id, buyerId, artistId, brief, budgetEtb, targetDate
        );
    }

    public void proposeTerms(BigDecimal proposedPriceEtb) {
        this.proposedPriceEtb = proposedPriceEtb;
        this.status = CommissionStatus.PROPOSED;
    }

    public void acceptTerms() {
        this.status = CommissionStatus.AGREED;
    }

    public void decline() {
        if (status != CommissionStatus.REQUESTED && status != CommissionStatus.PROPOSED) {
            throw new IllegalStateException("Only a pending request or proposal can be declined.");
        }
        this.status = CommissionStatus.DECLINED;
    }

    public void updateProgress(String progressNote) {
        this.progressNote = progressNote;
        this.status = CommissionStatus.IN_PROGRESS;
    }

    public void requestCancellation(UUID requesterId, String reason) {
        if (status != CommissionStatus.AGREED
                && status != CommissionStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Cancellation can only be requested for an active commission."
            );
        }

        if (!buyerId.equals(requesterId) && !artistId.equals(requesterId)) {
            throw new IllegalArgumentException(
                    "Only a commission participant can request cancellation."
            );
        }

        this.previousStatus = this.status;
        this.cancellationRequestedBy = requesterId;
        this.cancellationReason = reason;
        this.status = CommissionStatus.CANCELLATION_REQUESTED;
    }

    public void acceptCancellation(UUID responderId) {
        requireCancellationResponder(responderId);
        this.status = CommissionStatus.CANCELLED;
        this.previousStatus = null;
    }

    public void rejectCancellation(UUID responderId) {
        requireCancellationResponder(responderId);

        if (previousStatus == null) {
            throw new IllegalStateException(
                    "The previous commission status is missing."
            );
        }

        this.status = previousStatus;
        this.previousStatus = null;
        this.cancellationRequestedBy = null;
        this.cancellationReason = null;
    }

    public void markAwaitingBuyerConfirmation() {
        if (status != CommissionStatus.AGREED
                && status != CommissionStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Only an active commission can be marked as finished."
            );
        }

        this.status = CommissionStatus.AWAITING_BUYER_CONFIRMATION;
    }

    public void confirmCompletion() {
        if (status != CommissionStatus.AWAITING_BUYER_CONFIRMATION) {
            throw new IllegalStateException(
                    "The commission is not awaiting buyer confirmation."
            );
        }

        this.status = CommissionStatus.COMPLETED;
    }

    /** A mutual commercial transaction is the completion authority for an agreed commission. */
    public void markCommerciallyCompleted() {
        if (status != CommissionStatus.AGREED && status != CommissionStatus.IN_PROGRESS
                && status != CommissionStatus.AWAITING_BUYER_CONFIRMATION) {
            throw new IllegalStateException("Only an active agreed commission can be completed commercially.");
        }
        this.status = CommissionStatus.COMPLETED;
    }

    private void requireCancellationResponder(UUID responderId) {
        if (status != CommissionStatus.CANCELLATION_REQUESTED) {
            throw new IllegalStateException(
                    "There is no pending cancellation request."
            );
        }

        if (cancellationRequestedBy == null
                || cancellationRequestedBy.equals(responderId)) {
            throw new IllegalArgumentException(
                    "Only the other participant can respond to cancellation."
            );
        }

        if (!buyerId.equals(responderId) && !artistId.equals(responderId)) {
            throw new IllegalArgumentException(
                    "Only a commission participant can respond."
            );
        }
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getBuyerId() { return buyerId; }
    public UUID getArtistId() { return artistId; }
    public String getBrief() { return brief; }
    public BigDecimal getBudgetEtb() { return budgetEtb; }
    public LocalDate getTargetDate() { return targetDate; }
    public CommissionStatus getStatus() { return status; }
    public BigDecimal getProposedPriceEtb() { return proposedPriceEtb; }
    public String getProgressNote() { return progressNote; }
    public CommissionStatus getPreviousStatus() { return previousStatus; }
    public UUID getCancellationRequestedBy() { return cancellationRequestedBy; }
    public String getCancellationReason() { return cancellationReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
