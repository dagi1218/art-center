package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.api.AuthenticityDeclarationRequest;
import com.artcenter.artwork.domain.*;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.ArtworkStatusHistoryRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArtworkStatusServiceTest {
    private final UUID artistId = UUID.randomUUID();
    private final UUID artworkId = UUID.randomUUID();
    @Mock private ArtworkRepository artworks;
    @Mock private ArtworkStatusHistoryRepository history;
    @Mock private CurrentUserPort currentUser;
    @Mock private AuditTrailPort auditTrail;
    private ArtworkStatusService service;

    @BeforeEach
    void setUp() { service = new ArtworkStatusService(artworks, history, currentUser, auditTrail); }

    @Test
    void declarationIsArtistProvidedAndDoesNotChangeOtherStatusDimensions() {
        Artwork artwork = artwork();
        asArtist(artistId);
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artworks.save(any(Artwork.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.updateAuthenticityDeclaration(artworkId,
                new AuthenticityDeclarationRequest(" I created this work. ", "https://evidence.example/doc.pdf"));

        assertThat(response.authenticityDeclaration()).isEqualTo("I created this work.");
        assertThat(response.authenticityDeclarationSource()).isEqualTo("ARTIST_PROVIDED_NOT_INDEPENDENTLY_VERIFIED");
        assertThat(response.portfolioVisibility()).isEqualTo("PRIVATE");
        assertThat(response.saleAvailabilityStatus()).isEqualTo("Available");
        assertThat(response.auctionParticipationStatus()).isEqualTo("NOT_SUBMITTED");
        verify(history).save(any(ArtworkStatusHistory.class));
    }

    @Test
    void auctionParticipationTransitionRecordsHistoryWithoutChangingPortfolioOrSale() {
        Artwork artwork = artwork();
        asArtist(artistId);
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artworks.save(any(Artwork.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.transitionAuctionParticipation(artworkId, AuctionParticipationStatus.PENDING_REVIEW, "Submitted.");

        assertThat(artwork.getAuctionParticipationStatus()).isEqualTo(AuctionParticipationStatus.PENDING_REVIEW);
        assertThat(artwork.getLifecycleState()).isEqualTo(LifecycleState.DRAFT);
        assertThat(artwork.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(artwork.getCommercialStatus()).isEqualTo("Available");
        ArgumentCaptor<ArtworkStatusHistory> captor = ArgumentCaptor.forClass(ArtworkStatusHistory.class);
        verify(history).save(captor.capture());
        assertThat(captor.getValue().getDimension()).isEqualTo("AUCTION_PARTICIPATION");
        assertThat(captor.getValue().getPreviousValue()).isEqualTo("NOT_SUBMITTED");
        assertThat(captor.getValue().getNewValue()).isEqualTo("PENDING_REVIEW");
    }

    @Test
    void invalidAuctionParticipationTransitionIsRejectedWithoutSaving() {
        Artwork artwork = artwork();
        asArtist(artistId);
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));

        assertThatThrownBy(() -> service.transitionAuctionParticipation(
                artworkId, AuctionParticipationStatus.ACTIVE, "Invalid direct transition."))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode())
                        .isEqualTo("INVALID_AUCTION_PARTICIPATION_TRANSITION"));
        verify(artworks, never()).save(any(Artwork.class));
        verify(history, never()).save(any(ArtworkStatusHistory.class));
    }

    @Test
    void reservedArtworkCannotActivateForAuction() {
        Artwork artwork = artwork();
        artwork.transitionAuctionParticipation(AuctionParticipationStatus.PENDING_REVIEW);
        artwork.transitionAuctionParticipation(AuctionParticipationStatus.APPROVED);
        artwork.reserveForSale();
        when(artworks.findByIdForUpdate(artworkId)).thenReturn(Optional.of(artwork));

        assertThatThrownBy(() -> service.transitionAuctionFromSchedule(
                artworkId, AuctionParticipationStatus.ACTIVE, artistId, "Activate."))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("ARTWORK_NOT_AVAILABLE"));
        verify(artworks, never()).save(any(Artwork.class));
    }

    private Artwork artwork() {
        return Artwork.createDraft(artworkId, artistId, "Artist", "Title", "Oil", "10 x 10 cm",
                2020, LocalDate.of(2020, 1, 1), new BigDecimal("100"), null, null, "/image.jpg", false, Set.of());
    }

    private void asArtist(UUID id) {
        when(currentUser.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                id, "artist@example.com", true, true, "ACTIVE", Set.of("ARTIST")));
    }
}
