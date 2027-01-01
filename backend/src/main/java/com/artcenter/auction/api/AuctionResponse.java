package com.artcenter.auction.api;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuctionResponse(

        UUID id,
        UUID artworkId,
        UUID artistId,

        BigDecimal startingPrice,
        BigDecimal reservePrice,
        BigDecimal buyNowPrice,
        BigDecimal bidIncrement,

        Instant startsAt,
        Instant endsAt,

        AuctionStatus status,

        Instant createdAt,
        Instant updatedAt

) {

    public static AuctionResponse from(Auction auction) {
        return new AuctionResponse(
                auction.getId(),
                auction.getArtworkId(),
                auction.getArtistId(),
                auction.getStartingPrice(),
                auction.getReservePrice(),
                auction.getBuyNowPrice(),
                auction.getBidIncrement(),
                auction.getStartsAt(),
                auction.getEndsAt(),
                auction.getStatus(),
                auction.getCreatedAt(),
                auction.getUpdatedAt()
        );
    }
}
