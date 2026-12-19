package com.artcenter.artwork.application;

import java.math.BigDecimal;
import java.util.UUID;

public record CreatePrivateDraftCommand(
        UUID artistId,
        String artistName,
        String title,
        String medium,
        String dimensions,
        int year,
        BigDecimal priceEtb,
        String category,
        String description,
        String imageUrl,
        boolean authenticityConfirmed
) {
}
