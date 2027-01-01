package com.artcenter.sales.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "purchase_agreements")
public class PurchaseAgreement {
    @Id private UUID id;
    @Column(name = "reservation_id", nullable = false, unique = true) private UUID reservationId;
    @Column(name = "buyer_id", nullable = false) private UUID buyerId;
    @Column(name = "artwork_id", nullable = false) private UUID artworkId;
    @Column(name = "recorded_by", nullable = false) private UUID recordedBy;
    @Column(nullable = false, length = 500) private String terms;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected PurchaseAgreement() { }
    public static PurchaseAgreement create(UUID id, UUID reservationId, UUID buyerId, UUID artworkId, UUID recordedBy, String terms) {
        PurchaseAgreement agreement = new PurchaseAgreement();
        agreement.id = id; agreement.reservationId = reservationId; agreement.buyerId = buyerId;
        agreement.artworkId = artworkId; agreement.recordedBy = recordedBy; agreement.terms = terms;
        agreement.createdAt = Instant.now(); return agreement;
    }
    public UUID getId() { return id; }
    public UUID getReservationId() { return reservationId; }
    public UUID getBuyerId() { return buyerId; }
    public UUID getArtworkId() { return artworkId; }
    public UUID getRecordedBy() { return recordedBy; }
    public String getTerms() { return terms; }
    public Instant getCreatedAt() { return createdAt; }
}
