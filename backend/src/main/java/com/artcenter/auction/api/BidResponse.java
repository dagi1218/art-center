
package com.artcenter.auction.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BidResponse(
        UUID id,
        UUID auctionId,
        BigDecimal amount,
        Instant createdAt,
        boolean replayed
) {
}
