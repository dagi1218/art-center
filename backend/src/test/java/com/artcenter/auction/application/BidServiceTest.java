
package com.artcenter.auction.application;

import com.artcenter.auction.api.BidResponse;
import com.artcenter.auction.api.PlaceBidRequest;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.Bid;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.artwork.application.ArtworkVisibilityPolicy;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.idempotency.application.IdempotencyResult;
import com.artcenter.common.idempotency.application.IdempotencyService;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BidServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private BidRepository bidRepository;

    @Mock
    private ArtworkRepository artworkRepository;

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private IdempotencyService idempotencyService;

    private BidEligibilityValidator eligibilityValidator;
    private BidService bidService;

    private UUID auctionId;
    private AuthenticatedUserSummary buyer;

    @BeforeEach
    void setUp() {
        eligibilityValidator = new BidEligibilityValidator();

        bidService = new BidService(
                auctionRepository,
                bidRepository,
                artworkRepository,
                currentUserPort,
                eligibilityValidator,
                idempotencyService,
                new ArtworkVisibilityPolicy(),
                null
        );

        Artwork visibleArtwork = mock(Artwork.class);
        lenient().when(visibleArtwork.getLifecycleState()).thenReturn(LifecycleState.PUBLISHED);
        lenient().when(visibleArtwork.getVisibility()).thenReturn(Visibility.PUBLIC);
        lenient().when(artworkRepository.findById(any())).thenReturn(Optional.of(visibleArtwork));

        auctionId = UUID.randomUUID();

        buyer = new AuthenticatedUserSummary(
                UUID.randomUUID(),
                "buyer@example.com",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER")
        );

        when(currentUserPort.requireCurrentUser())
                .thenReturn(buyer);
    }

    @Test
    void shouldAcceptFirstBidAtStartingPrice() {
        Auction auction = createActiveAuction();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        when(bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                ))
                .thenReturn(Optional.empty());

        when(bidRepository.save(any(Bid.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Execute the supplied business operation so these tests
        // exercise the actual BidService logic.
        when(idempotencyService.execute(
                any(UUID.class),
                anyString(),
                any(UUID.class),
                any(),
                anyInt(),
                eq(BidResponse.class),
                any()
        )).thenAnswer(invocation -> {
            Supplier<BidResponse> action = invocation.getArgument(6);

            return new IdempotencyResult<>(
                    201,
                    action.get(),
                    false
            );
        });

        PlaceBidRequest request =
                new PlaceBidRequest(new BigDecimal("100.00"));

        IdempotencyResult<BidResponse> result = bidService.placeBid(
                auctionId,
                request,
                UUID.randomUUID()
        );

        assertThat(result.status()).isEqualTo(201);
        assertThat(result.replayed()).isFalse();
        assertThat(result.body().amount())
                .isEqualByComparingTo("100.00");

        verify(bidRepository).save(any(Bid.class));
    }

    @Test
    void shouldRejectFirstBidBelowStartingPrice() {
        Auction auction = createActiveAuction();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        when(bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                ))
                .thenReturn(Optional.empty());

        // Execute the supplied business operation so these tests
        // exercise the actual BidService logic.
        when(idempotencyService.execute(
                any(UUID.class),
                anyString(),
                any(UUID.class),
                any(),
                anyInt(),
                eq(BidResponse.class),
                any()
        )).thenAnswer(invocation -> {
            Supplier<BidResponse> action = invocation.getArgument(6);

            return new IdempotencyResult<>(
                    201,
                    action.get(),
                    false
            );
        });

        PlaceBidRequest request =
                new PlaceBidRequest(new BigDecimal("90.00"));

        assertThatThrownBy(() -> bidService.placeBid(
                auctionId,
                request,
                UUID.randomUUID()
        )).isInstanceOf(DomainException.class);

        verify(bidRepository, never()).save(any(Bid.class));
    }

    @Test
    void shouldRequireHighestBidPlusIncrement() {
        Auction auction = createActiveAuction();

        Bid previousBid = Bid.create(
                auctionId,
                UUID.randomUUID(),
                new BigDecimal("100.00")
        );

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        when(bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                ))
                .thenReturn(Optional.of(previousBid));

        when(bidRepository.save(any(Bid.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Execute the supplied business operation so these tests
        // exercise the actual BidService logic.
        when(idempotencyService.execute(
                any(UUID.class),
                anyString(),
                any(UUID.class),
                any(),
                anyInt(),
                eq(BidResponse.class),
                any()
        )).thenAnswer(invocation -> {
            Supplier<BidResponse> action = invocation.getArgument(6);

            return new IdempotencyResult<>(
                    201,
                    action.get(),
                    false
            );
        });

        PlaceBidRequest request =
                new PlaceBidRequest(new BigDecimal("110.00"));

        IdempotencyResult<BidResponse> result = bidService.placeBid(
                auctionId,
                request,
                UUID.randomUUID()
        );

        assertThat(result.body().amount())
                .isEqualByComparingTo("110.00");

        verify(bidRepository).save(any(Bid.class));
    }

    @Test
    void shouldRejectBidBelowRequiredIncrement() {
        Auction auction = createActiveAuction();

        Bid previousBid = Bid.create(
                auctionId,
                UUID.randomUUID(),
                new BigDecimal("100.00")
        );

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        when(bidRepository
                .findFirstByAuctionIdAndStatusOrderByAmountDescCreatedAtAsc(
                        auctionId,
                        BidStatus.ACTIVE
                ))
                .thenReturn(Optional.of(previousBid));
        // Execute the supplied business operation so these tests
        // exercise the actual BidService logic.
        when(idempotencyService.execute(
                any(UUID.class),
                anyString(),
                any(UUID.class),
                any(),
                anyInt(),
                eq(BidResponse.class),
                any()
        )).thenAnswer(invocation -> {
            Supplier<BidResponse> action = invocation.getArgument(6);

            return new IdempotencyResult<>(
                    201,
                    action.get(),
                    false
            );
        });

        PlaceBidRequest request =
                new PlaceBidRequest(new BigDecimal("105.00"));

        assertThatThrownBy(() -> bidService.placeBid(
                auctionId,
                request,
                UUID.randomUUID()
        )).isInstanceOf(DomainException.class);

        verify(bidRepository, never()).save(any(Bid.class));
    }

    @Test
    void shouldRejectBidOnInactiveAuction() {
        Auction auction = createActiveAuction();
        auction.closeWithoutWinner(Instant.now());

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        // Execute the supplied business operation so these tests
        // exercise the actual BidService logic.
        when(idempotencyService.execute(
                any(UUID.class),
                anyString(),
                any(UUID.class),
                any(),
                anyInt(),
                eq(BidResponse.class),
                any()
        )).thenAnswer(invocation -> {
                Supplier<BidResponse> action = invocation.getArgument(6);

                return new IdempotencyResult<>(
                        201,
                        action.get(),
                        false
                );
        });

        PlaceBidRequest request =
                new PlaceBidRequest(new BigDecimal("100.00"));

        assertThatThrownBy(() -> bidService.placeBid(
                auctionId,
                request,
                UUID.randomUUID()
        )).isInstanceOf(DomainException.class);

        verify(bidRepository, never()).save(any(Bid.class));
    }

    @Test
    void shouldRejectBidWhenAuctionDoesNotExist() {
        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.empty());

        // Execute the supplied business operation so these tests
        // exercise the actual BidService logic.
        when(idempotencyService.execute(
                any(UUID.class),
                anyString(),
                any(UUID.class),
                any(),
                anyInt(),
                eq(BidResponse.class),
                any()
        )).thenAnswer(invocation -> {
            Supplier<BidResponse> action = invocation.getArgument(6);

            return new IdempotencyResult<>(
                    201,
                    action.get(),
                    false
            );
        });

        PlaceBidRequest request =
                new PlaceBidRequest(new BigDecimal("100.00"));

        assertThatThrownBy(() -> bidService.placeBid(
                auctionId,
                request,
                UUID.randomUUID()
        )).isInstanceOf(DomainException.class);

        verify(bidRepository, never()).save(any(Bid.class));
    }

    @Test
    void shouldRejectBidWhenArtworkIsAdministrativelyRestricted() {
        Auction auction = createActiveAuction();
        Artwork restricted = mock(Artwork.class);
        when(restricted.getLifecycleState()).thenReturn(LifecycleState.PUBLISHED);
        when(restricted.getVisibility()).thenReturn(Visibility.PUBLIC);
        when(restricted.isAdministrativelyRestricted()).thenReturn(true);

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));
        when(artworkRepository.findById(auction.getArtworkId()))
                .thenReturn(Optional.of(restricted));
        when(idempotencyService.execute(
                any(UUID.class),
                anyString(),
                any(UUID.class),
                any(),
                anyInt(),
                eq(BidResponse.class),
                any()
        )).thenAnswer(invocation -> {
            Supplier<BidResponse> action = invocation.getArgument(6);
            return new IdempotencyResult<>(201, action.get(), false);
        });

        assertThatThrownBy(() -> bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("100.00")),
                UUID.randomUUID()
        )).isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("AUCTION_NOT_FOUND"));
        verify(bidRepository, never()).save(any(Bid.class));
    }

    @Test
    void shouldRejectBuyerWithInactiveAccount() {
        AuthenticatedUserSummary inactiveBuyer =
                new AuthenticatedUserSummary(
                        UUID.randomUUID(),
                        "inactive@example.com",
                        true,
                        true,
                        "PENDING_VERIFICATION",
                        Set.of("BUYER")
                );

        when(currentUserPort.requireCurrentUser())
                .thenReturn(inactiveBuyer);

        // Execute the supplied business operation so these tests
        // exercise the actual BidService logic.
        when(idempotencyService.execute(
                any(UUID.class),
                anyString(),
                any(UUID.class),
                any(),
                anyInt(),
                eq(BidResponse.class),
                any()
        )).thenAnswer(invocation -> {
            Supplier<BidResponse> action = invocation.getArgument(6);

            return new IdempotencyResult<>(
                    201,
                    action.get(),
                    false
            );
        });

        PlaceBidRequest request =
                new PlaceBidRequest(new BigDecimal("100.00"));

        assertThatThrownBy(() -> bidService.placeBid(
                auctionId,
                request,
                UUID.randomUUID()
        )).isInstanceOf(DomainException.class);

        verify(auctionRepository, never())
                .findByIdForUpdate(any(UUID.class));

        verify(bidRepository, never()).save(any(Bid.class));
    }

    @Test
    void shouldWithdrawBidWhenBidBelongsToCurrentBuyer() {
        Auction auction = createActiveAuction();
        UUID bidId = UUID.randomUUID();

        Bid bid = mock(Bid.class);

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));
        when(bidRepository.findById(bidId))
                .thenReturn(Optional.of(bid));
        when(bid.getAuctionId()).thenReturn(auctionId);
        when(bid.getBidderId()).thenReturn(buyer.id());

        bidService.withdrawBid(auctionId, bidId);

        verify(bid).withdraw();
    }

    @Test
    void shouldRejectWithdrawalWhenBidBelongsToAnotherBuyer() {
        Auction auction = createActiveAuction();
        UUID bidId = UUID.randomUUID();

        Bid bid = mock(Bid.class);

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));
        when(bidRepository.findById(bidId))
                .thenReturn(Optional.of(bid));
        when(bid.getAuctionId()).thenReturn(auctionId);
        when(bid.getBidderId()).thenReturn(UUID.randomUUID());

        assertThatThrownBy(() ->
                bidService.withdrawBid(auctionId, bidId)
        ).isInstanceOf(DomainException.class);

        verify(bid, never()).withdraw();
    }

    @Test
    void shouldRejectWithdrawalWhenAuctionIsClosed() {
        Auction auction = createActiveAuction();
        auction.closeWithoutWinner(Instant.now());

        UUID bidId = UUID.randomUUID();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        assertThatThrownBy(() ->
                bidService.withdrawBid(auctionId, bidId)
        ).isInstanceOf(DomainException.class);

        verify(bidRepository, never()).findById(any(UUID.class));
    }

    @Test
    void shouldRejectWithdrawalWhenBidDoesNotExist() {
        Auction auction = createActiveAuction();
        UUID bidId = UUID.randomUUID();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));
        when(bidRepository.findById(bidId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                bidService.withdrawBid(auctionId, bidId)
        ).isInstanceOf(DomainException.class);
    }

    private Auction createActiveAuction() {
        Instant now = Instant.now();

        Auction auction = Auction.create(
                auctionId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                null,
                null,
                new BigDecimal("10.00"),
                now.minusSeconds(60),
                now.plusSeconds(3600)
        );

        auction.approve();
        auction.activate();

        assertThat(auction.getStatus())
                .isEqualTo(AuctionStatus.ACTIVE);

        return auction;
    }
}
