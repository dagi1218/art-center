package com.artcenter.sales.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "commercial_transactions")
public class CommercialTransaction {
    @Id private UUID id;
    @Enumerated(EnumType.STRING) @Column(name = "source_type", nullable = false, length = 24) private SourceType sourceType;
    @Column(name = "source_id", nullable = false) private UUID sourceId;
    @Column(name = "buyer_id", nullable = false) private UUID buyerId;
    @Column(name = "artist_id", nullable = false) private UUID artistId;
    @Column(name = "artwork_id") private UUID artworkId;
    @Column(name = "commission_id") private UUID commissionId;
    @Column(nullable = false, length = 1000) private String terms;
    @Column(name = "payment_amount_etb", precision = 14, scale = 2) private BigDecimal paymentAmountEtb;
    @Column(name = "payment_method", length = 80) private String paymentMethod;
    @Column(name = "payment_reference", length = 200) private String paymentReference;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private Status status;
    @Column(name = "buyer_confirmed_at") private Instant buyerConfirmedAt;
    @Column(name = "artist_confirmed_at") private Instant artistConfirmedAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "completed_at") private Instant completedAt;
    protected CommercialTransaction() { }
    public static CommercialTransaction create(UUID id, SourceType type, UUID sourceId, UUID buyerId, UUID artistId,
            UUID artworkId, UUID commissionId, String terms, BigDecimal paymentAmountEtb, String paymentMethod, String paymentReference) {
        CommercialTransaction tx = new CommercialTransaction(); tx.id=id; tx.sourceType=type; tx.sourceId=sourceId;
        tx.buyerId=buyerId; tx.artistId=artistId; tx.artworkId=artworkId; tx.commissionId=commissionId;
        tx.terms=terms; tx.paymentAmountEtb=paymentAmountEtb; tx.paymentMethod=paymentMethod; tx.paymentReference=paymentReference;
        tx.status=Status.AWAITING_CONFIRMATION; tx.createdAt=Instant.now(); return tx;
    }
    public boolean confirm(UUID userId, Instant now) {
        if (status == Status.COMPLETED) return false;
        if (buyerId.equals(userId)) { if (buyerConfirmedAt == null) buyerConfirmedAt = now; }
        else if (artistId.equals(userId)) { if (artistConfirmedAt == null) artistConfirmedAt = now; }
        else throw new IllegalArgumentException("Only transaction participants can confirm.");
        if (buyerConfirmedAt != null && artistConfirmedAt != null) { status=Status.COMPLETED; completedAt=now; return true; }
        return false;
    }
    public UUID getId(){return id;} public SourceType getSourceType(){return sourceType;} public UUID getSourceId(){return sourceId;}
    public UUID getBuyerId(){return buyerId;} public UUID getArtistId(){return artistId;} public UUID getArtworkId(){return artworkId;}
    public UUID getCommissionId(){return commissionId;} public String getTerms(){return terms;} public BigDecimal getPaymentAmountEtb(){return paymentAmountEtb;} public String getPaymentMethod(){return paymentMethod;}
    public String getPaymentReference(){return paymentReference;} public Status getStatus(){return status;}
    public Instant getBuyerConfirmedAt(){return buyerConfirmedAt;} public Instant getArtistConfirmedAt(){return artistConfirmedAt;}
    public Instant getCreatedAt(){return createdAt;} public Instant getCompletedAt(){return completedAt;}
    public enum SourceType { DIRECT_SALE, COMMISSION }
    public enum Status { AWAITING_CONFIRMATION, COMPLETED }
}
