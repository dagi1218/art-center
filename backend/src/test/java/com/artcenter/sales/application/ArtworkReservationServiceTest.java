package com.artcenter.sales.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.AuctionSaleOfferRepository;
import com.artcenter.sales.infrastructure.CommercialTransactionRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.sales.api.RecordPurchaseAgreementRequest;
import com.artcenter.sales.api.ReleaseReservationRequest;
import com.artcenter.sales.api.ReserveArtworkRequest;
import com.artcenter.sales.domain.ArtworkReservation;
import com.artcenter.sales.infrastructure.ArtworkReservationRepository;
import com.artcenter.sales.infrastructure.PurchaseAgreementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ArtworkReservationServiceTest {
    @Mock ArtworkRepository artworks;
    @Mock ArtworkReservationRepository reservations;
    @Mock PurchaseAgreementRepository agreements;
    @Mock AuctionRepository auctions;
    @Mock AuctionSaleOfferRepository auctionOffers;
    @Mock CommercialTransactionRepository transactions;
    @Mock CurrentUserPort users;
    ArtworkReservationService service;
    UUID artistId, buyerId, artworkId;
    Artwork artwork;

    @BeforeEach void setUp() {
        service = new ArtworkReservationService(artworks, reservations, agreements, auctions, auctionOffers, transactions, users);
        artistId = UUID.randomUUID(); buyerId = UUID.randomUUID(); artworkId = UUID.randomUUID();
        artwork = mock(Artwork.class);
        lenient().when(artwork.getId()).thenReturn(artworkId);
        when(artwork.getArtistId()).thenReturn(artistId);
        lenient().when(artwork.getCommercialStatus()).thenReturn("Available");
        lenient().when(artwork.getLifecycleState()).thenReturn(LifecycleState.PUBLISHED);
        lenient().when(artworks.findByIdForUpdate(artworkId)).thenReturn(Optional.of(artwork));
        lenient().when(users.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(artistId, "artist@example.test", true, true, "ACTIVE", Set.of("ARTIST")));
        lenient().when(auctions.existsByArtworkIdAndStatusIn(eq(artworkId), any())).thenReturn(false);
        lenient().when(auctionOffers.existsCommitmentForArtwork(eq(artworkId), any())).thenReturn(false);
        lenient().when(transactions.existsByArtworkIdAndStatus(eq(artworkId), any())).thenReturn(false);
        lenient().when(reservations.findByArtworkIdAndStatus(eq(artworkId), eq("ACTIVE")))
            .thenReturn(Optional.empty());
    }

    @Test void artistCanReserveAvailableArtworkForBuyer() {
        when(reservations.save(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.reserve(artworkId, new ReserveArtworkRequest(buyerId, "Buyer committed to purchase"));
        assertThat(result.buyerId()).isEqualTo(buyerId);
        assertThat(result.actorId()).isEqualTo(artistId);
        verify(artwork).reserveForSale();
    }

    @Test void reservationRejectsArtworkWithExistingAvailabilityCommitment() {
        when(artwork.getCommercialStatus()).thenReturn("Reserved");
        assertThatThrownBy(() -> service.reserve(artworkId, new ReserveArtworkRequest(buyerId, "Commitment")))
                .isInstanceOf(DomainException.class).hasMessageContaining("not currently available");
        verify(reservations, never()).save(any());
    }

        @Test void reservationRejectsActiveReservationRecordEvenIfAvailabilityIsStale() {
        when(reservations.findByArtworkIdAndStatus(artworkId, "ACTIVE"))
            .thenReturn(Optional.of(ArtworkReservation.create(UUID.randomUUID(), artworkId, buyerId, artistId, "Existing commitment")));
        assertThatThrownBy(() -> service.reserve(artworkId, new ReserveArtworkRequest(UUID.randomUUID(), "New commitment")))
            .isInstanceOf(DomainException.class).hasMessageContaining("already has an active direct-sale reservation");
        verify(reservations, never()).save(any());
        }

    @Test void agreementAutomaticallyCreatesReservationAndPersistsAgreement() {
        when(reservations.findByArtworkIdAndStatus(artworkId, "ACTIVE")).thenReturn(Optional.empty());
        when(reservations.save(any())).thenAnswer(call -> call.getArgument(0));
        when(agreements.save(any())).thenAnswer(call -> call.getArgument(0));
        var agreement = service.recordAgreement(new RecordPurchaseAgreementRequest(artworkId, buyerId, "Agreed price and delivery"));
        assertThat(agreement.buyerId()).isEqualTo(buyerId);
        verify(artwork).reserveForSale();
    }

    @Test void agreementRejectsDifferentBuyerFromActiveReservation() {
        ArtworkReservation active = ArtworkReservation.create(UUID.randomUUID(), artworkId, UUID.randomUUID(), artistId, "Earlier commitment");
        when(reservations.findByArtworkIdAndStatus(artworkId, "ACTIVE")).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> service.recordAgreement(new RecordPurchaseAgreementRequest(artworkId, buyerId, "Terms")))
                .isInstanceOf(DomainException.class).hasMessageContaining("another buyer");
        verify(agreements, never()).save(any());
    }

    @Test void buyerCanCancelAndReservationHistoryIsRetained() {
        UUID reservationId = UUID.randomUUID();
        ArtworkReservation active = ArtworkReservation.create(reservationId, artworkId, buyerId, artistId, "Original commitment");
        when(users.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(buyerId, "buyer@example.test", true, true, "ACTIVE", Set.of("BUYER")));
        when(reservations.findById(reservationId)).thenReturn(Optional.of(active));
        service.release(reservationId, new ReleaseReservationRequest("CANCELLED", "Buyer withdrew"));
        assertThat(active.getStatus()).isEqualTo("RELEASED");
        assertThat(active.getReleasedAt()).isNotNull();
        verify(artwork).releaseSaleReservation();
    }

    @Test void activeAuctionBlocksManualReservation() {
        when(auctions.existsByArtworkIdAndStatusIn(eq(artworkId), any())).thenReturn(true);
        assertThatThrownBy(() -> service.reserve(artworkId, new ReserveArtworkRequest(buyerId, "Commitment")))
                .isInstanceOf(DomainException.class).hasMessageContaining("active auction");
        verify(reservations, never()).save(any());
    }

    @Test void unresolvedAuctionWinnerOfferBlocksDirectSaleReservation() {
        when(auctionOffers.existsCommitmentForArtwork(eq(artworkId), any())).thenReturn(true);
        assertThatThrownBy(() -> service.reserve(artworkId, new ReserveArtworkRequest(buyerId, "Commitment")))
                .isInstanceOf(DomainException.class).hasMessageContaining("unresolved auction winner commitment");
        verify(reservations, never()).save(any());
    }
}
