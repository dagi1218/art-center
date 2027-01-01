package com.artcenter.auction.infrastructure;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuctionRepository extends JpaRepository<Auction, UUID> {

    Optional<Auction> findByArtworkId(UUID artworkId);

    Optional<Auction> findByIdAndArtistId(UUID auctionId, UUID artistId);

    boolean existsByArtworkId(UUID artworkId);

    boolean existsByArtworkIdAndStatusIn(UUID artworkId, List<AuctionStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Auction a WHERE a.id = :auctionId")
    Optional<Auction> findByIdForUpdate(
            @Param("auctionId") UUID auctionId
    );

    List<Auction> findByStatusAndStartsAtLessThanEqual(
            AuctionStatus status,
            Instant currentTime
    );

    List<Auction> findByStatusAndEndsAtLessThanEqual(
            AuctionStatus status,
            Instant currentTime
    );

    List<Auction> findByStatusAndEndsAtBetween(
            AuctionStatus status,
            Instant start,
            Instant end
    );

    List<Auction> findByStatusAndStartsAtAfter(
            AuctionStatus status,
            Instant currentTime
    );

    List<Auction> findByStatusInOrderByStartsAtAsc(List<AuctionStatus> statuses);
}
