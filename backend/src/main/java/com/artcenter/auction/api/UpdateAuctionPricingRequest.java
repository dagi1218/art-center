package com.artcenter.auction.api;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdateAuctionPricingRequest(

        @NotNull(message = "Starting price is required.")
        BigDecimal startingPrice,

        BigDecimal reservePrice,

        BigDecimal buyNowPrice,

        @NotNull(message = "Bid increment is required.")
        BigDecimal bidIncrement

) {}