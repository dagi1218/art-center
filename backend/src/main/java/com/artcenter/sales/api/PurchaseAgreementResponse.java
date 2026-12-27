package com.artcenter.sales.api;
import com.artcenter.sales.domain.PurchaseAgreement;
import java.time.Instant;
import java.util.UUID;
public record PurchaseAgreementResponse(UUID id, UUID reservationId, UUID artworkId, UUID buyerId, UUID recordedBy, String terms, Instant createdAt) {
    public static PurchaseAgreementResponse from(PurchaseAgreement a) { return new PurchaseAgreementResponse(a.getId(), a.getReservationId(), a.getArtworkId(), a.getBuyerId(), a.getRecordedBy(), a.getTerms(), a.getCreatedAt()); }
}
