package com.artcenter.auction.api;

import com.artcenter.auction.domain.AuctionOutcome;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BuyNowResponse(
        UUID auctionId,
        UUID artworkId,
        UUID buyerId,
        BigDecimal amount,
        AuctionOutcome outcome,
        Instant closedAt,
        boolean replayed
) {
}