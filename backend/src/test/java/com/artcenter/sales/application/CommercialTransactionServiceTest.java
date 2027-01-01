package com.artcenter.sales.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.sales.api.CreateCommercialTransactionRequest;
import com.artcenter.sales.domain.ArtworkReservation;
import com.artcenter.sales.domain.CommercialTransaction;
import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.domain.CommissionStatus;
import com.artcenter.sales.domain.PurchaseAgreement;
import com.artcenter.sales.infrastructure.ArtworkReservationRepository;
import com.artcenter.sales.infrastructure.CommercialTransactionRepository;
import com.artcenter.sales.infrastructure.CommissionRequestRepository;
import com.artcenter.sales.infrastructure.PurchaseAgreementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommercialTransactionServiceTest {
    @Mock CommercialTransactionRepository transactions;
    @Mock PurchaseAgreementRepository agreements;
    @Mock CommissionRequestRepository commissions;
    @Mock ArtworkRepository artworks;
    @Mock ArtworkReservationRepository reservations;
    @Mock CurrentUserPort users;

    private CommercialTransactionService service;
    private UUID buyerId;
    private UUID artistId;
    private UUID artworkId;
    private UUID agreementId;

    @BeforeEach
    void setUp() {
        service = new CommercialTransactionService(transactions, agreements, commissions, artworks, reservations, users);
        buyerId = UUID.randomUUID();
        artistId = UUID.randomUUID();
        artworkId = UUID.randomUUID();
        agreementId = UUID.randomUUID();
    }

    private void currentUser(UUID id) {
        when(users.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                id, "participant@example.test", true, true, "ACTIVE", Set.of("BUYER", "ARTIST")));
    }

    @Test
    void directSaleStoresPaymentAsParticipantReportedInformation() {
        currentUser(buyerId);
        Artwork artwork = mock(Artwork.class);
        PurchaseAgreement agreement = PurchaseAgreement.create(
                agreementId, UUID.randomUUID(), buyerId, artworkId, artistId, "Price and delivery agreed");
        ArtworkReservation reservation = ArtworkReservation.create(
                agreement.getReservationId(), artworkId, buyerId, artistId, "Purchase agreement recorded");
        when(transactions.findBySourceTypeAndSourceId(CommercialTransaction.SourceType.DIRECT_SALE, agreementId))
                .thenReturn(Optional.empty());
        when(agreements.findById(agreementId)).thenReturn(Optional.of(agreement));
        when(artworks.findByIdForUpdate(artworkId)).thenReturn(Optional.of(artwork));
        when(artwork.getCommercialStatus()).thenReturn("Reserved");
        when(artwork.getId()).thenReturn(artworkId);
        when(artwork.getArtistId()).thenReturn(artistId);
        when(reservations.findById(agreement.getReservationId())).thenReturn(Optional.of(reservation));
        when(transactions.save(any(CommercialTransaction.class))).thenAnswer(invocation -> invocation.getArgument(0));
        BigDecimal reportedAmount = new BigDecimal("1250.50");

        var response = service.create(new CreateCommercialTransactionRequest(
                CreateCommercialTransactionRequest.SourceType.DIRECT_SALE,
                agreementId,
                reportedAmount,
                "Bank transfer",
                "buyer-reported-reference"));

        assertThat(response.status()).isEqualTo("AWAITING_CONFIRMATION");
        assertThat(response.paymentAmountEtb()).isEqualByComparingTo(reportedAmount);
        assertThat(response.paymentMethod()).isEqualTo("Bank transfer");
        assertThat(response.paymentReference()).isEqualTo("buyer-reported-reference");
        verify(transactions).save(any(CommercialTransaction.class));
        verifyNoInteractions(commissions);
    }

    @Test
    void repeatedCreateForSameSourceReturnsExistingTransaction() {
        currentUser(buyerId);
        CommercialTransaction existing = CommercialTransaction.create(
                UUID.randomUUID(), CommercialTransaction.SourceType.DIRECT_SALE, agreementId,
                buyerId, artistId, artworkId, null, "Agreed terms", null, null, null);
        when(transactions.findBySourceTypeAndSourceId(CommercialTransaction.SourceType.DIRECT_SALE, agreementId))
                .thenReturn(Optional.of(existing));

        var response = service.create(new CreateCommercialTransactionRequest(
                CreateCommercialTransactionRequest.SourceType.DIRECT_SALE, agreementId,
                null, null, null));

        assertThat(response.id()).isEqualTo(existing.getId());
        verify(transactions, never()).save(any());
        verifyNoInteractions(agreements, commissions, artworks, reservations);
    }

    @Test
    void outsiderCannotReuseOrConfirmTransaction() {
        UUID outsiderId = UUID.randomUUID();
        CommercialTransaction existing = CommercialTransaction.create(
                UUID.randomUUID(), CommercialTransaction.SourceType.DIRECT_SALE, agreementId,
                buyerId, artistId, artworkId, null, "Agreed terms", null, null, null);
        currentUser(outsiderId);
        when(transactions.findBySourceTypeAndSourceId(CommercialTransaction.SourceType.DIRECT_SALE, agreementId))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.create(new CreateCommercialTransactionRequest(
                CreateCommercialTransactionRequest.SourceType.DIRECT_SALE, agreementId, null, null, null)))
                .isInstanceOf(DomainException.class).hasMessageContaining("Only a transaction participant");
        verify(transactions, never()).save(any());
    }

    @Test
    void directSaleIsSoldOnlyAfterBothParticipantsConfirmAndRetryIsIdempotent() {
        UUID reservationId = UUID.randomUUID();
        CommercialTransaction transaction = CommercialTransaction.create(
                UUID.randomUUID(), CommercialTransaction.SourceType.DIRECT_SALE, agreementId,
                buyerId, artistId, artworkId, null, "Agreed terms", null, null, null);
        Artwork artwork = mock(Artwork.class);
        PurchaseAgreement agreement = PurchaseAgreement.create(
                agreementId, reservationId, buyerId, artworkId, artistId, "Agreed terms");
        ArtworkReservation reservation = ArtworkReservation.create(
                reservationId, artworkId, buyerId, artistId, "Purchase agreement recorded");
        when(transactions.findByIdForUpdate(transaction.getId())).thenReturn(Optional.of(transaction));
        when(artworks.findByIdForUpdate(artworkId)).thenReturn(Optional.of(artwork));
        when(agreements.findById(agreementId)).thenReturn(Optional.of(agreement));
        when(reservations.findById(reservationId)).thenReturn(Optional.of(reservation));

        currentUser(buyerId);
        var first = service.confirm(transaction.getId());
        assertThat(first.status()).isEqualTo("AWAITING_CONFIRMATION");
        assertThat(transaction.getBuyerConfirmedAt()).isNotNull();
        assertThat(transaction.getArtistConfirmedAt()).isNull();
        verifyNoInteractions(artworks);

        currentUser(artistId);
        var completed = service.confirm(transaction.getId());
        assertThat(completed.status()).isEqualTo("COMPLETED");
        assertThat(transaction.getCompletedAt()).isNotNull();
        assertThat(reservation.getStatus()).isEqualTo("COMPLETED");
        assertThat(reservation.getReleaseReason()).contains("both transaction participants confirmed");
        verify(artwork).markSold();

        service.confirm(transaction.getId());
        verify(artwork, times(1)).markSold();
    }

    @Test
    void commissionTransactionRetainsCommissionAndCompletesCommissionAfterMutualConfirmation() {
        UUID commissionId = UUID.randomUUID();
        CommissionRequest commission = CommissionRequest.create(
                commissionId, buyerId, artistId, "Commission brief", new BigDecimal("5000"), null);
        commission.proposeTerms(new BigDecimal("4500"));
        commission.acceptTerms();
        when(transactions.findBySourceTypeAndSourceId(CommercialTransaction.SourceType.COMMISSION, commissionId))
                .thenReturn(Optional.empty());
        when(commissions.findById(commissionId)).thenReturn(Optional.of(commission));
        when(transactions.save(any(CommercialTransaction.class))).thenAnswer(invocation -> invocation.getArgument(0));
        currentUser(buyerId);

        var created = service.create(new CreateCommercialTransactionRequest(
                CreateCommercialTransactionRequest.SourceType.COMMISSION, commissionId, null, null, null));
        ArgumentCaptor<CommercialTransaction> transactionCaptor = ArgumentCaptor.forClass(CommercialTransaction.class);
        verify(transactions).save(transactionCaptor.capture());
        CommercialTransaction transaction = transactionCaptor.getValue();

        assertThat(created.commissionId()).isEqualTo(commissionId);
        assertThat(created.artworkId()).isNull();

        when(transactions.findByIdForUpdate(created.id())).thenReturn(Optional.of(transaction));
        currentUser(buyerId);
        service.confirm(created.id());
        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.AGREED);

        currentUser(artistId);
        var completed = service.confirm(created.id());
        assertThat(completed.status()).isEqualTo("COMPLETED");
        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.COMPLETED);
        verifyNoInteractions(artworks, reservations, agreements);
    }
}
