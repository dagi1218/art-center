package com.artcenter.auction.api;

import com.artcenter.auction.domain.AuctionSaleOffer;
import com.artcenter.auction.domain.AuctionOfferStatus;
import com.artcenter.auction.domain.AuctionPaymentReportStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuctionOfferResponse(
        UUID id,
        UUID auctionId,
        UUID bidId,
        UUID bidderId,
        BigDecimal bidAmountEtb,
        AuctionOfferStatus status,
        AuctionPaymentReportStatus paymentReportStatus,
        Instant responseDeadlineAt,
        Instant paymentReportDeadlineAt,
        Instant createdAt,
        Instant respondedAt,
        Instant paymentReportedAt,
        String failureReason
) {
    public static AuctionOfferResponse from(AuctionSaleOffer offer) {
        return new AuctionOfferResponse(
                offer.getId(), offer.getAuctionId(), offer.getBidId(), offer.getBidderId(),
                offer.getBidAmount(), offer.getStatus(), offer.getPaymentReportStatus(),
                offer.getResponseDeadlineAt(), offer.getPaymentReportDeadlineAt(),
                offer.getCreatedAt(), offer.getRespondedAt(), offer.getPaymentReportedAt(),
                offer.getFailureReason()
        );
    }
}