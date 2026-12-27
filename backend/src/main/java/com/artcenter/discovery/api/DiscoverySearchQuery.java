package com.artcenter.discovery.api;

import java.math.BigDecimal;

public record DiscoverySearchQuery(
        String type,
        String medium,
        String category,
        BigDecimal minPriceEtb,
        BigDecimal maxPriceEtb,
        String availability,
        String location,
        String institutionType,
        String sort
) {
}
