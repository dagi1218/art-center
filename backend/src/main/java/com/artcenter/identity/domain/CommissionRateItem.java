package com.artcenter.identity.domain;

import java.math.BigDecimal;

/**
 * Informational commission pricing guidance entry displayed on an artist's profile (ART-116).
 * Not a binding quote; final price and terms are negotiated via the commission workflow (ART-4).
 */
public record CommissionRateItem(
        String category,
        BigDecimal startingPriceEtb,
        String unit,
        String turnaroundEstimate,
        String notes
) {
}
