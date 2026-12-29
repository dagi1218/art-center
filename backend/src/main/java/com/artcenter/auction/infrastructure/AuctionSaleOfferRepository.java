package com.artcenter.auction.infrastructure;

import com.artcenter.auction.domain.AuctionOfferStatus;
import com.artcenter.auction.domain.AuctionSaleOffer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuctionSaleOfferRepository extends JpaRepository<AuctionSaleOffer, UUID> {

    @Query("""
            SELECT CASE WHEN COUNT(o) > 0 THEN true ELSE false END
            FROM AuctionSaleOffer o
            JOIN Auction a ON a.id = o.auctionId
            WHERE a.artworkId = :artworkId AND o.status IN :statuses
            """)
    boolean existsCommitmentForArtwork(
            @Param("artworkId") UUID artworkId,
            @Param("statuses") List<AuctionOfferStatus> statuses
    );

    List<AuctionSaleOffer> findAllByAuctionIdOrderByCreatedAtAscIdAsc(UUID auctionId);

    List<AuctionSaleOffer> findAllByAuctionIdAndStatusOrderByCreatedAtAsc(
            UUID auctionId,
            AuctionOfferStatus status
    );

    List<AuctionSaleOffer> findAllByStatusAndResponseDeadlineAtLessThanEqual(
            AuctionOfferStatus status,
            Instant deadline
    );

    List<AuctionSaleOffer> findAllByStatusAndPaymentReportDeadlineAtLessThanEqual(
            AuctionOfferStatus status,
            Instant deadline
    );
}