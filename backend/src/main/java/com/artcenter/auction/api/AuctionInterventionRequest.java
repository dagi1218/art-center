package com.artcenter.auction.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AuctionInterventionRequest(@NotBlank @Size(max = 500) String reason) {
}
