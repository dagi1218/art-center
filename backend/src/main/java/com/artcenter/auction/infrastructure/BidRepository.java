
package com.artcenter.auction.infrastructure;

import com.artcenter.auction.domain.Bid;
import com.artcenter.auction.domain.BidStatus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BidRepository extends JpaRepository<Bid, UUID> {

    Optional<Bid> findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
            UUID auctionId,
            BidStatus status
    );

    List<Bid> findAllByAuctionIdOrderByCreatedAtDescIdDesc(
        UUID auctionId
);

    List<UUID> findDistinctBidderIdByAuctionIdAndStatus(UUID auctionId, BidStatus status);
}
