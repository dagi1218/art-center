package com.artcenter.sales.api;
import com.artcenter.sales.domain.CommercialTransaction;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.UUID;
public record CommercialTransactionResponse(UUID id, String sourceType, UUID sourceId, UUID buyerId, UUID artistId,
        UUID artworkId, UUID commissionId, String terms, BigDecimal paymentAmountEtb, String paymentMethod, String paymentReference, String status,
        Instant buyerConfirmedAt, Instant artistConfirmedAt, Instant createdAt, Instant completedAt) {
    public static CommercialTransactionResponse from(CommercialTransaction t) { return new CommercialTransactionResponse(
            t.getId(),t.getSourceType().name(),t.getSourceId(),t.getBuyerId(),t.getArtistId(),t.getArtworkId(),t.getCommissionId(),
            t.getTerms(),t.getPaymentAmountEtb(),t.getPaymentMethod(),t.getPaymentReference(),t.getStatus().name(),t.getBuyerConfirmedAt(),
            t.getArtistConfirmedAt(),t.getCreatedAt(),t.getCompletedAt()); }
}
