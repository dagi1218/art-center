package com.artcenter.discovery.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record DiscoverySearchItem(
        DiscoverySearchContentType contentType,
        UUID id,
        String title,
        String subtitle,
        String snippet,
        String imageUrl,
        String location,
        String medium,
        String category,
        BigDecimal priceEtb,
        String institutionType,
        String verificationStatus,
        Instant updatedAt
) {
}
