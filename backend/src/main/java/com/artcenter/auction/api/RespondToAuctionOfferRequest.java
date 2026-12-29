package com.artcenter.auction.api;

import jakarta.validation.constraints.NotNull;

public record RespondToAuctionOfferRequest(@NotNull Decision decision) {
    public enum Decision {
        ACCEPT,
        DECLINE
    }
}