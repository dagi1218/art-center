package com.artcenter.auction.api;

import jakarta.validation.constraints.NotNull;

public record AuctionPaymentReportRequest(@NotNull PaymentStatus status) {
    public enum PaymentStatus {
        PAID,
        NOT_PAID
    }
}