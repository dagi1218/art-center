package com.artcenter.auction.application;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionOfferStatus;
import com.artcenter.auction.domain.AuctionOutcome;
import com.artcenter.auction.domain.AuctionSaleOffer;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.domain.Bid;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.AuctionSaleOfferRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuctionOutcomeServiceTest {

    private AuctionRepository auctionRepository;
    private BidRepository bidRepository;
    private AuctionSaleOfferRepository offerRepository;
        private ArtworkRepository artworkRepository;
    private AuctionOutcomeService service;
    private Instant now;
    private Auction auction;
    private UUID auctionId;

    @BeforeEach
    void setUp() {
        now = Instant.now();
        auctionId = UUID.randomUUID();
        auctionRepository = mock(AuctionRepository.class);
        bidRepository = mock(BidRepository.class);
        offerRepository = mock(AuctionSaleOfferRepository.class);
        artworkRepository = mock(ArtworkRepository.class);
        service = new AuctionOutcomeService(
                auctionRepository,
                bidRepository,
                offerRepository,
                artworkRepository,
                mock(CurrentUserPort.class),
                mock(ApplicationEventPublisher.class),
                48,
                72
        );
        auction = activeAuction(new BigDecimal("150.00"));
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(auction));
        when(artworkRepository.findByIdForUpdate(auction.getArtworkId()))
                .thenReturn(Optional.of(mock(com.artcenter.artwork.domain.Artwork.class)));
        when(offerRepository.findAllByAuctionIdOrderByCreatedAtAscIdAsc(any(UUID.class)))
                .thenReturn(List.of());
        when(offerRepository.save(any(AuctionSaleOffer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void awardsHighestActiveBidWhenReserveIsMetAndCreatesOffer() {
        UUID winnerId = UUID.randomUUID();
        UUID bidId = UUID.randomUUID();
        Bid highestBid = mock(Bid.class);
        when(highestBid.getId()).thenReturn(bidId);
        when(highestBid.getBidderId()).thenReturn(winnerId);
        when(highestBid.getAmount()).thenReturn(new BigDecimal("175.00"));
        when(highestBid.getStatus()).thenReturn(BidStatus.ACTIVE);
        when(bidRepository.findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                auctionId, BidStatus.ACTIVE
        )).thenReturn(Optional.of(highestBid));
        when(bidRepository.findAllByAuctionIdOrderByCreatedAtDescIdDesc(auctionId))
                .thenReturn(List.of(highestBid));

        boolean finalized = service.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isTrue();
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.CLOSED);
        assertThat(auction.getOutcome()).isEqualTo(AuctionOutcome.BID_WON);
        assertThat(auction.getWinnerId()).isEqualTo(winnerId);
        assertThat(auction.getWinningBidId()).isEqualTo(bidId);
        assertThat(auction.getWinningAmount()).isEqualByComparingTo("175.00");
        assertThat(auction.getClosedAt()).isEqualTo(now);
        verify(offerRepository).save(any(AuctionSaleOffer.class));
    }

    @Test
    void closesWithoutWinnerWhenNoActiveBidsExist() {
        when(bidRepository.findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                auctionId, BidStatus.ACTIVE
        )).thenReturn(Optional.empty());

        boolean finalized = service.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isTrue();
        assertThat(auction.getOutcome()).isEqualTo(AuctionOutcome.NO_WINNER);
        assertThat(auction.getWinnerId()).isNull();
        verify(offerRepository, never()).save(any(AuctionSaleOffer.class));
    }

    @Test
    void closesWithoutWinnerWhenReserveIsNotMet() {
        Bid highestBid = mock(Bid.class);
        when(highestBid.getAmount()).thenReturn(new BigDecimal("125.00"));
        when(bidRepository.findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                auctionId, BidStatus.ACTIVE
        )).thenReturn(Optional.of(highestBid));

        boolean finalized = service.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isTrue();
        assertThat(auction.getOutcome()).isEqualTo(AuctionOutcome.NO_WINNER);
        assertThat(auction.getWinnerId()).isNull();
        verify(offerRepository, never()).save(any(AuctionSaleOffer.class));
    }

    @Test
    void closedAuctionOffersHighestBidMeetingReserveAndSkipsPreviousOffer() {
        auction.closeWithWinningBid(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("250.00"), now);
        Bid first = bid("250.00");
        Bid next = bid("200.00");
        AuctionSaleOffer previousOffer = AuctionSaleOffer.create(first, now.plusSeconds(3600));
        when(offerRepository.findAllByAuctionIdOrderByCreatedAtAscIdAsc(auctionId))
                .thenReturn(List.of(previousOffer));
        when(bidRepository.findAllByAuctionIdOrderByCreatedAtDescIdDesc(auctionId))
                .thenReturn(List.of(first, next));

        service.startWinningOffer(auction, now);

        org.mockito.ArgumentCaptor<AuctionSaleOffer> offerCaptor =
                org.mockito.ArgumentCaptor.forClass(AuctionSaleOffer.class);
        verify(offerRepository).save(offerCaptor.capture());
        assertThat(offerCaptor.getValue().getBidderId()).isEqualTo(next.getBidderId());
        assertThat(offerCaptor.getValue().getStatus()).isEqualTo(AuctionOfferStatus.PENDING_RESPONSE);
    }

    @Test
    void doesNotOfferBidBelowReserve() {
        auction.closeWithWinningBid(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("175.00"), now);
        when(bidRepository.findAllByAuctionIdOrderByCreatedAtDescIdDesc(auctionId))
                .thenReturn(List.of(bid("149.99")));

        service.startWinningOffer(auction, now);

        verify(offerRepository, never()).save(any(AuctionSaleOffer.class));
    }

    @Test
    void doesNotFinalizeAuctionThatHasNotExpired() {
        Auction futureAuction = Auction.create(
                auctionId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("100.00"),
                new BigDecimal("150.00"), new BigDecimal("200.00"), new BigDecimal("5.00"),
                now.minusSeconds(60), now.plusSeconds(3600)
        );
        futureAuction.approve();
        futureAuction.activate();
        when(auctionRepository.findByIdForUpdate(auctionId)).thenReturn(Optional.of(futureAuction));

        boolean finalized = service.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isFalse();
        assertThat(futureAuction.getStatus()).isEqualTo(AuctionStatus.ACTIVE);
    }

        @Test
        void doesNotSelectWinnerForExpiredPausedAuction() {
                auction.pause(now);

                boolean finalized = service.finalizeExpiredAuction(auctionId, now);

                assertThat(finalized).isFalse();
                assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PAUSED);
                verify(bidRepository, never()).findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                                auctionId, BidStatus.ACTIVE);
                verify(artworkRepository, never()).findByIdForUpdate(auction.getArtworkId());
        }

    private Auction activeAuction(BigDecimal reserve) {
        Auction result = Auction.create(
                auctionId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("100.00"),
                reserve, new BigDecimal("200.00"), new BigDecimal("5.00"),
                now.minusSeconds(3600), now.minusSeconds(60)
        );
        result.approve();
        result.activate();
        return result;
    }

    private Bid bid(String amount) {
        return Bid.create(auctionId, UUID.randomUUID(), new BigDecimal(amount));
    }
}
