
package com.artcenter.auction.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record PlaceBidRequest(

        @NotNull(message = "Bid amount is required.")
        @DecimalMin(
                value = "0.01",
                message = "Bid amount must be greater than zero."
        )
        @Digits(
                integer = 12,
                fraction = 2,
                message = "Bid amount must have at most two decimal places."
        )
        BigDecimal amount

) {
}
