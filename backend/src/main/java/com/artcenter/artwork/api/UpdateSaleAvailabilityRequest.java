package com.artcenter.artwork.api;

import com.artcenter.artwork.domain.SaleAvailabilityStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateSaleAvailabilityRequest(
        @NotNull SaleAvailabilityStatus status,
        @Size(max = 500) String reason
) { }
