
package com.artcenter.auction.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.auction.api.BuyNowResponse;
import com.artcenter.auction.domain.Auction;
import com.artcenter.auction.domain.AuctionOutcome;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.idempotency.application.IdempotencyResult;
import com.artcenter.common.idempotency.application.IdempotencyService;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;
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
class BuyNowServiceTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private ArtworkRepository artworkRepository;

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private BidEligibilityValidator eligibilityValidator;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private Artwork artwork;

    private BuyNowService buyNowService;

    private AuthenticatedUserSummary buyer;
    private UUID auctionId;
    private UUID artworkId;
    private UUID idempotencyKey;
    private Instant now;

    @BeforeEach
    void setUp() {
        buyNowService = new BuyNowService(
                auctionRepository,
                artworkRepository,
                currentUserPort,
                eligibilityValidator,
                idempotencyService,
                eventPublisher
        );

        now = Instant.now();
        auctionId = UUID.randomUUID();
        artworkId = UUID.randomUUID();
        idempotencyKey = UUID.randomUUID();

        buyer = new AuthenticatedUserSummary(
                UUID.randomUUID(),
                "buyer@example.com",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER")
        );

        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);
    }

    @Test
    void shouldAllowBuyNowForActiveAuction() {
        Auction auction = createActiveAuction();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        stubEligibleArtwork();
        stubFirstIdempotencyExecution();

        IdempotencyResult<BuyNowResponse> result =
                buyNowService.buyNow(auctionId, idempotencyKey);

        assertThat(result.body().outcome())
                .isEqualTo(AuctionOutcome.BUY_NOW);
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.CLOSED);

        verify(artwork).reserveForBuyNow();
    }

    @Test
    void shouldRejectBuyNowWhenAuctionHasNoBuyNowPrice() {
        Auction auction = Auction.create(
                auctionId,
                artworkId,
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                null,
                null,
                new BigDecimal("5.00"),
                now.minusSeconds(60),
                now.plusSeconds(3600)
        );

        auction.approve();
        auction.activate();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        stubFirstIdempotencyExecution();

        assertThatThrownBy(() ->
                buyNowService.buyNow(auctionId, idempotencyKey)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("does not have a buy-now option");

        verifyNoInteractions(artworkRepository);
    }

    @Test
    void shouldRejectBuyNowWhenAuctionHasEnded() {
        Auction auction = Auction.create(
                auctionId,
                artworkId,
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                null,
                new BigDecimal("500.00"),
                new BigDecimal("5.00"),
                now.minusSeconds(3600),
                now.minusSeconds(60)
        );

        auction.approve();
        auction.activate();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        stubFirstIdempotencyExecution();

        assertThatThrownBy(() ->
                buyNowService.buyNow(auctionId, idempotencyKey)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("auction has ended");

        verifyNoInteractions(artworkRepository);
    }

    @Test
    void shouldRejectBuyNowForAlreadyClosedAuction() {
        Auction auction = createActiveAuction();
        auction.closeWithoutWinner(now);

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        stubFirstIdempotencyExecution();

        assertThatThrownBy(() ->
                buyNowService.buyNow(auctionId, idempotencyKey)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("only available for active");

        verifyNoInteractions(artworkRepository);
    }

    @Test
    void shouldRejectBuyNowWhenArtworkIsNotPublished() {
        Auction auction = createActiveAuction();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        stubArtworkLookup();

        when(artwork.getLifecycleState())
                .thenReturn(LifecycleState.DRAFT);

        stubFirstIdempotencyExecution();

        assertThatThrownBy(() ->
                buyNowService.buyNow(auctionId, idempotencyKey)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("no longer eligible for purchase");

        verify(artwork, never()).reserveForBuyNow();
    }

    @Test
    void shouldRejectBuyNowForModerationRestrictedArtwork() {
        Auction auction = createActiveAuction();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        stubArtworkLookup();

        when(artwork.isModerationRestricted()).thenReturn(true);

        stubFirstIdempotencyExecution();

        assertThatThrownBy(() ->
                buyNowService.buyNow(auctionId, idempotencyKey)
        ).isInstanceOf(DomainException.class)
        .hasMessageContaining("no longer eligible for purchase");

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.ACTIVE);

        verify(artwork, never()).reserveForBuyNow();
        }

    @Test
    void shouldRejectBuyNowWhenArtworkIsNotPublicOrUnlisted() {
        Auction auction = createActiveAuction();

        when(auctionRepository.findByIdForUpdate(auctionId))
                .thenReturn(Optional.of(auction));

        stubArtworkLookup();

        when(artwork.getLifecycleState())
                .thenReturn(LifecycleState.PUBLISHED);

        when(artwork.getVisibility())
                .thenReturn(Visibility.PRIVATE);

        stubFirstIdempotencyExecution();

        assertThatThrownBy(() ->
                buyNowService.buyNow(auctionId, idempotencyKey)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("no longer eligible for purchase");

        verify(artwork, never()).reserveForBuyNow();
    }

    @Test
    void shouldRejectBuyNowWhenBuyerIsNotEligible() {
        stubFirstIdempotencyExecution();

        doThrow(new DomainException(
                org.springframework.http.HttpStatus.FORBIDDEN,
                "BUYER_ROLE_REQUIRED",
                "Only registered buyers can perform this action."
        )).when(eligibilityValidator).validate(buyer);

        assertThatThrownBy(() ->
                buyNowService.buyNow(auctionId, idempotencyKey)
        ).isInstanceOf(DomainException.class)
         .hasMessageContaining("Only registered buyers");

        verifyNoInteractions(auctionRepository);
        verifyNoInteractions(artworkRepository);
    }

    @Test
    void shouldReturnReplayedResponseWhenIdempotencyKeyWasAlreadyUsed() {
        BuyNowResponse previousResponse = new BuyNowResponse(
                auctionId,
                artworkId,
                buyer.id(),
                new BigDecimal("500.00"),
                AuctionOutcome.BUY_NOW,
                now,
                false
        );

        when(idempotencyService.execute(
                eq(buyer.id()),
                eq("BUY_NOW"),
                eq(idempotencyKey),
                any(),
                eq(200),
                eq(BuyNowResponse.class),
                any()
        )).thenReturn(new IdempotencyResult<>(
                200,
                previousResponse,
                true
        ));

        IdempotencyResult<BuyNowResponse> result =
                buyNowService.buyNow(auctionId, idempotencyKey);

        assertThat(result.replayed()).isTrue();
        assertThat(result.body().replayed()).isTrue();
        assertThat(result.body().auctionId()).isEqualTo(auctionId);

        verifyNoInteractions(auctionRepository);
        verifyNoInteractions(artworkRepository);
    }

    private void stubArtworkLookup() {
        when(artworkRepository.findByIdForUpdate(artworkId))
                .thenReturn(Optional.of(artwork));
    }

    private void stubEligibleArtwork() {
        stubArtworkLookup();

        when(artwork.getLifecycleState())
                .thenReturn(LifecycleState.PUBLISHED);

        when(artwork.getVisibility())
                .thenReturn(Visibility.PUBLIC);
    }

    private void stubFirstIdempotencyExecution() {
        when(idempotencyService.execute(
                eq(buyer.id()),
                eq("BUY_NOW"),
                eq(idempotencyKey),
                any(),
                eq(200),
                eq(BuyNowResponse.class),
                any()
        )).thenAnswer(invocation -> {
            Supplier<BuyNowResponse> action = invocation.getArgument(6);

            return new IdempotencyResult<>(
                    200,
                    action.get(),
                    false
            );
        });
    }

    private Auction createScheduledAuction() {
        Auction auction = Auction.create(
                auctionId,
                artworkId,
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                null,
                new BigDecimal("500.00"),
                new BigDecimal("5.00"),
                now.plusSeconds(600),
                now.plusSeconds(3600)
        );

        auction.approve();
        auction.schedule();

        return auction;
    }

    private Auction createActiveAuction() {
        Auction auction = Auction.create(
                auctionId,
                artworkId,
                UUID.randomUUID(),
                new BigDecimal("100.00"),
                null,
                new BigDecimal("500.00"),
                new BigDecimal("5.00"),
                now.minusSeconds(60),
                now.plusSeconds(3600)
        );

        auction.approve();
        auction.activate();

        return auction;
    }
}
