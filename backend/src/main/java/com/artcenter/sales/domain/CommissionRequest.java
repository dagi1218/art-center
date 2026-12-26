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
    @Column(nullable = false, length = 24)
    private CommissionStatus status;

    @Column(name = "proposed_price_etb", precision = 14, scale = 2)
    private BigDecimal proposedPriceEtb;

    @Column(name = "progress_note", length = 1000)
    private String progressNote;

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

    public void updateProgress(String progressNote) {
        this.progressNote = progressNote;
        this.status = CommissionStatus.IN_PROGRESS;
    }
    public void cancel() {
        this.status = CommissionStatus.CANCELLED;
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

    public UUID getId() {
        return id;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getArtistId() {
        return artistId;
    }

    public String getBrief() {
        return brief;
    }

    public BigDecimal getBudgetEtb() {
        return budgetEtb;
    }

    public LocalDate getTargetDate() {
        return targetDate;
    }

    public CommissionStatus getStatus() {
        return status;
    }

    public BigDecimal getProposedPriceEtb() {
        return proposedPriceEtb;
    }

    public String getProgressNote() {
        return progressNote;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
