
package com.artcenter.auction.application;

import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionOutcome;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.domain.Bid;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.communication.application.LifecycleNotificationType;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.ArgumentCaptor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuctionOutcomeServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private BidRepository bidRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private AuctionOutcomeService outcomeService;

    private Instant now;
    private Auction auction;
    private UUID auctionId;

    @BeforeEach
    void setUp() {
        now = Instant.now();
        auctionId = UUID.randomUUID();

        auction = Auction.create(
                auctionId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                new BigDecimal("150.00"),
                new BigDecimal("200.00"),
                new BigDecimal("5.00"),
                now.minusSeconds(3600),
                now.minusSeconds(60)
        );

        auction.approve();
        auction.activate();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));
    }

    @Test
    void shouldAwardHighestActiveBidWhenReserveIsMet() {
        UUID winnerId = UUID.randomUUID();
        UUID bidId = UUID.randomUUID();

        Bid highestBid = mock(Bid.class);

        when(highestBid.getId()).thenReturn(bidId);
        when(highestBid.getBidderId()).thenReturn(winnerId);
        when(highestBid.getAmount())
                .thenReturn(new BigDecimal("175.00"));

        when(bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                ))
                .thenReturn(Optional.of(highestBid));

        boolean finalized =
                outcomeService.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isTrue();
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.CLOSED);
        assertThat(auction.getOutcome()).isEqualTo(AuctionOutcome.BID_WON);
        assertThat(auction.getWinnerId()).isEqualTo(winnerId);
        assertThat(auction.getWinningBidId()).isEqualTo(bidId);
        assertThat(auction.getWinningAmount())
                .isEqualByComparingTo("175.00");
        assertThat(auction.getClosedAt()).isEqualTo(now);
        ArgumentCaptor<AuctionLifecycleEvent> eventCaptor =
                ArgumentCaptor.forClass(AuctionLifecycleEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().auctionId()).isEqualTo(auctionId);
        assertThat(eventCaptor.getValue().type()).isEqualTo(LifecycleNotificationType.AUCTION_CLOSED);
        assertThat(eventCaptor.getValue().eventId()).isNotNull();
    }

    @Test
    void shouldCloseWithoutWinnerWhenThereAreNoActiveBids() {
        when(bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                ))
                .thenReturn(Optional.empty());

        boolean finalized =
                outcomeService.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isTrue();
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.CLOSED);
        assertThat(auction.getOutcome()).isEqualTo(AuctionOutcome.NO_WINNER);
        assertThat(auction.getWinnerId()).isNull();
        assertThat(auction.getWinningBidId()).isNull();
        assertThat(auction.getWinningAmount()).isNull();
    }

    @Test
    void shouldCloseWithoutWinnerWhenReserveIsNotMet() {
        Bid highestBid = mock(Bid.class);

        when(highestBid.getAmount())
                .thenReturn(new BigDecimal("125.00"));

        when(bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                ))
                .thenReturn(Optional.of(highestBid));

        boolean finalized =
                outcomeService.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isTrue();
        assertThat(auction.getOutcome()).isEqualTo(AuctionOutcome.NO_WINNER);
        assertThat(auction.getWinnerId()).isNull();
        assertThat(auction.getWinningAmount()).isNull();
    }

    @Test
    void shouldAllowWinningBidWhenReservePriceIsNotConfigured() {
        Auction noReserveAuction = Auction.create(
                auctionId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                null,
                new BigDecimal("200.00"),
                new BigDecimal("5.00"),
                now.minusSeconds(3600),
                now.minusSeconds(60)
        );

        noReserveAuction.approve();
        noReserveAuction.activate();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(noReserveAuction));

        UUID winnerId = UUID.randomUUID();
        UUID bidId = UUID.randomUUID();
        Bid highestBid = mock(Bid.class);

        when(highestBid.getId()).thenReturn(bidId);
        when(highestBid.getBidderId()).thenReturn(winnerId);
        when(highestBid.getAmount())
                .thenReturn(new BigDecimal("110.00"));

        when(bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                ))
                .thenReturn(Optional.of(highestBid));

        outcomeService.finalizeExpiredAuction(auctionId, now);

        assertThat(noReserveAuction.getOutcome())
                .isEqualTo(AuctionOutcome.BID_WON);
        assertThat(noReserveAuction.getWinnerId()).isEqualTo(winnerId);
    }

    @Test
    void shouldNotFinalizeAuctionThatHasNotExpired() {
        Auction futureAuction = Auction.create(
                auctionId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                new BigDecimal("150.00"),
                new BigDecimal("200.00"),
                new BigDecimal("5.00"),
                now.minusSeconds(60),
                now.plusSeconds(3600)
        );

        futureAuction.approve();
        futureAuction.activate();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(futureAuction));

        boolean finalized =
                outcomeService.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isFalse();
        assertThat(futureAuction.getStatus())
                .isEqualTo(AuctionStatus.ACTIVE);

        verifyNoInteractions(bidRepository);
    }

    @Test
    void shouldNotFinalizeAuctionTwice() {
        auction.closeWithoutWinner(now.minusSeconds(10));

        boolean finalized =
                outcomeService.finalizeExpiredAuction(auctionId, now);

        assertThat(finalized).isFalse();
        assertThat(auction.getOutcome()).isEqualTo(AuctionOutcome.NO_WINNER);

        verifyNoInteractions(bidRepository);
    }
}
