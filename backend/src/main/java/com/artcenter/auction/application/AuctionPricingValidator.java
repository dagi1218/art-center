package com.artcenter.auction.application;

import com.artcenter.common.exception.DomainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class AuctionPricingValidator {

    private final AuctionPricingProperties properties;

    public AuctionPricingValidator(AuctionPricingProperties properties) {
        this.properties = properties;
    }

    public void validate(
            BigDecimal startingPrice,
            BigDecimal reservePrice,
            BigDecimal buyNowPrice,
            BigDecimal bidIncrement
    ) {
        validatePrice("startingPrice", startingPrice, true);
        validatePrice("reservePrice", reservePrice, false);
        validatePrice("buyNowPrice", buyNowPrice, false);

        validateBidIncrement(bidIncrement);

        if (reservePrice != null
                && reservePrice.compareTo(startingPrice) < 0) {
            reject(
                    "INVALID_RESERVE_PRICE",
                    "Reserve price cannot be lower than the starting price."
            );
        }

        if (buyNowPrice != null
                && buyNowPrice.compareTo(startingPrice) <= 0) {
            reject(
                    "INVALID_BUY_NOW_PRICE",
                    "Buy-now price must be greater than the starting price."
            );
        }
    }

    private void validatePrice(
            String field,
            BigDecimal value,
            boolean required
    ) {
        if (value == null) {
            if (required) {
                reject(
                        "MISSING_" + field.toUpperCase(),
                        field + " is required."
                );
            }
            return;
        }

        if (value.compareTo(properties.getMinimumPrice()) < 0) {
            reject(
                    "PRICE_BELOW_MINIMUM",
                    field + " is below the platform minimum."
            );
        }

        if (value.compareTo(properties.getMaximumPrice()) > 0) {
            reject(
                    "PRICE_ABOVE_MAXIMUM",
                    field + " exceeds the platform maximum."
            );
        }

        if (value.stripTrailingZeros().scale() > 2) {
            reject(
                    "INVALID_PRICE_PRECISION",
                    field + " cannot have more than two decimal places."
            );
        }
    }

    private void validateBidIncrement(BigDecimal bidIncrement) {
        if (bidIncrement == null) {
            reject(
                    "MISSING_BID_INCREMENT",
                    "Bid increment is required."
            );
        }

        if (bidIncrement.compareTo(
                properties.getMinimumBidIncrement()) < 0) {
            reject(
                    "BID_INCREMENT_BELOW_MINIMUM",
                    "Bid increment is below the platform minimum."
            );
        }

        if (bidIncrement.compareTo(
                properties.getMaximumBidIncrement()) > 0) {
            reject(
                    "BID_INCREMENT_ABOVE_MAXIMUM",
                    "Bid increment exceeds the platform maximum."
            );
        }

        if (bidIncrement.stripTrailingZeros().scale() > 2) {
            reject(
                    "INVALID_BID_INCREMENT_PRECISION",
                    "Bid increment cannot have more than two decimal places."
            );
        }
    }

    private void reject(String code, String message) {
        throw new DomainException(
                HttpStatus.BAD_REQUEST,
                code,
                message
        );
    }
}
