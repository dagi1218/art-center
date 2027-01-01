package com.artcenter.auction.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@ConfigurationProperties(prefix = "artcenter.auction.pricing")
public class AuctionPricingProperties {

    private BigDecimal minimumPrice;
    private BigDecimal maximumPrice;
    private BigDecimal minimumBidIncrement;
    private BigDecimal maximumBidIncrement;

    public BigDecimal getMinimumPrice() {
        return minimumPrice;
    }

    public void setMinimumPrice(BigDecimal minimumPrice) {
        this.minimumPrice = minimumPrice;
    }

    public BigDecimal getMaximumPrice() {
        return maximumPrice;
    }

    public void setMaximumPrice(BigDecimal maximumPrice) {
        this.maximumPrice = maximumPrice;
    }

    public BigDecimal getMinimumBidIncrement() {
        return minimumBidIncrement;
    }

    public void setMinimumBidIncrement(BigDecimal minimumBidIncrement) {
        this.minimumBidIncrement = minimumBidIncrement;
    }

    public BigDecimal getMaximumBidIncrement() {
        return maximumBidIncrement;
    }

    public void setMaximumBidIncrement(BigDecimal maximumBidIncrement) {
        this.maximumBidIncrement = maximumBidIncrement;
    }
}
