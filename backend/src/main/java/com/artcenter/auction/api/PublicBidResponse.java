
package com.artcenter.auction.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PublicBidResponse(
        UUID id,
        BigDecimal amount,
        Instant createdAt
) {
}
