package com.artcenter.auction.api;

import com.artcenter.auction.domain.AuctionOfferStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AuctionFailureReportRequest(
        @NotNull Outcome outcome,
        @NotBlank @Size(max = 500) String reason
) {
    public enum Outcome {
        FAILED,
        CANCELLED
    }

    public AuctionOfferStatus toStatus() {
        return outcome == Outcome.FAILED
                ? AuctionOfferStatus.FAILED
                : AuctionOfferStatus.CANCELLED;
    }
}