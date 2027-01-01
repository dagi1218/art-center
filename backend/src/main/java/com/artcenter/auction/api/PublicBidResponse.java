
package com.artcenter.auction.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.artcenter.auction.domain.BidStatus;

public record PublicBidResponse(
        UUID id,
        BigDecimal amount,
        Instant createdAt,
        BidStatus status
) {
}
