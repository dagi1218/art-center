package com.artcenter.auction.application;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.Bid;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AuctionOutcomeService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;

    public AuctionOutcomeService(
            AuctionRepository auctionRepository,
            BidRepository bidRepository
    ) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
    }

    @Transactional
    public boolean finalizeExpiredAuction(
            UUID auctionId,
            Instant now
    ) {
        Auction auction = auctionRepository
                .findByIdForUpdate(auctionId)
                .orElse(null);

        // Another request or scheduler execution may already have
        // finalized this auction.
        if (auction == null
                || auction.getStatus()
                    != com.artcenter.auction.domain.AuctionStatus.ACTIVE
                || auction.getEndsAt().isAfter(now)) {
            return false;
        }

        Bid highestBid = bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                )
                .orElse(null);

        if (highestBid == null) {
            auction.closeWithoutWinner(now);
            return true;
        }

        boolean reserveMet = auction.getReservePrice() == null
                || highestBid.getAmount()
                    .compareTo(auction.getReservePrice()) >= 0;

        if (!reserveMet) {
            auction.closeWithoutWinner(now);
            return true;
        }

        auction.closeWithWinningBid(
                highestBid.getBidderId(),
                highestBid.getId(),
                highestBid.getAmount(),
                now
        );

        return true;
    }
}