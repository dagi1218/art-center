package com.artcenter.auction.api;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreateAuctionRequest(

        @NotNull(message = "Artwork ID is required.")
        UUID artworkId,

        @NotNull(message = "Starting price is required.")
        BigDecimal startingPrice,

        BigDecimal reservePrice,

        BigDecimal buyNowPrice,

        @NotNull(message = "Bid increment is required.")
        BigDecimal bidIncrement,

        @NotNull(message = "Auction start time is required.")
        Instant startsAt,

        @NotNull(message = "Auction end time is required.")
        Instant endsAt

) {
}
