package com.artcenter.auction.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record ExtendAuctionRequest(
        @NotNull Instant endsAt,
        @NotBlank @Size(max = 500) String reason
) {
}
