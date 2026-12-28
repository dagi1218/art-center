package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.api.PublishArtworkRequest;
import com.artcenter.artwork.api.UpdateArtworkMetadataRequest;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
class ArtworkPortfolioServiceTest {
    private final UUID artistId = UUID.randomUUID();
    private final UUID artworkId = UUID.randomUUID();
    @Mock private ArtworkRepository artworks;
    @Mock private CurrentUserPort currentUser;
    @Mock private AuditTrailPort auditTrail;
    private ArtworkPortfolioService service;

    @BeforeEach
    void setUp() {
        service = new ArtworkPortfolioService(artworks, currentUser, auditTrail, new ArtworkVisibilityPolicy());
        org.mockito.Mockito.lenient().when(currentUser.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                artistId, "artist@example.com", true, true, "ACTIVE", Set.of("ARTIST")));
    }

    @Test
    void validMetadataUpdatesImmediatelyAndNormalizesTags() {
        Artwork artwork = artwork();
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artworks.save(any(Artwork.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.updateMetadata(artworkId, new UpdateArtworkMetadataRequest(
                "New title", "New description", List.of(" Abstract ", "LANDSCAPE"),
                "Acrylic", "20 x 30 cm", LocalDate.of(2022, 4, 5)));

        assertThat(response.title()).isEqualTo("New title");
        assertThat(response.tags()).containsExactly("abstract", "landscape");
        assertThat(response.year()).isEqualTo(2022);
    }

    @Test
    void invalidDateLeavesExistingArtworkUntouched() {
        Artwork artwork = artwork();
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));

        assertThatThrownBy(() -> service.updateMetadata(artworkId, new UpdateArtworkMetadataRequest(
                "New title", "New description", List.of(), "Acrylic", "20 x 30 cm", LocalDate.now().plusDays(1))))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("INVALID_ARTWORK_DATE"));

        assertThat(artwork.getTitle()).isEqualTo("Original title");
        verify(artworks, never()).save(any(Artwork.class));
    }

    @Test
    void publicationChangesPortfolioStateButLeavesSaleAndAuctionStatesAlone() {
        Artwork artwork = artwork();
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artworks.save(any(Artwork.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.publish(artworkId, new PublishArtworkRequest(Visibility.UNLISTED));

        assertThat(response.lifecycleState()).isEqualTo(LifecycleState.PUBLISHED.name());
        assertThat(response.visibility()).isEqualTo(Visibility.UNLISTED.name());
        assertThat(response.status()).isEqualTo("Available");
        verify(auditTrail).record(artistId, "ARTWORK_PUBLISHED", "ARTWORK", artworkId.toString(),
                "DRAFT/PRIVATE", "PUBLISHED/UNLISTED", "Artist published portfolio artwork.");
    }

    @Test
    void publicArtworkVisibleToAnonymousWhilePrivateDraftIsHidden() {
        Artwork draft = artwork();
        when(artworks.findById(artworkId)).thenReturn(Optional.of(draft));
        when(currentUser.findCurrentUser()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getArtwork(artworkId))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("ARTWORK_NOT_FOUND"));

        draft.publish(Visibility.PUBLIC);
        var response = service.getArtwork(artworkId);
        assertThat(response.id()).isEqualTo(artworkId);
        assertThat(response.visibility()).isEqualTo(Visibility.PUBLIC.name());
    }

    @Test
    void unlistedPublishedArtworkIsVisibleByDirectAccess() {
        Artwork artwork = artwork();
        artwork.publish(Visibility.UNLISTED);
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(currentUser.findCurrentUser()).thenReturn(Optional.empty());

        var response = service.getArtwork(artworkId);
        assertThat(response.visibility()).isEqualTo(Visibility.UNLISTED.name());
    }

    @Test
    void archivedAndRestrictedArtworksStayHiddenFromAnonymousCallers() {
        Artwork archived = artwork();
        archived.publish(Visibility.PUBLIC);
        archived.archive();
        when(artworks.findById(artworkId)).thenReturn(Optional.of(archived));
        when(currentUser.findCurrentUser()).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getArtwork(artworkId))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("ARTWORK_NOT_FOUND"));

        Artwork restricted = artwork();
        restricted.publish(Visibility.PUBLIC);
        restricted.setAdministrativeRestriction(true, "Policy review");
        when(artworks.findById(artworkId)).thenReturn(Optional.of(restricted));
        assertThatThrownBy(() -> service.getArtwork(artworkId))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("ARTWORK_NOT_FOUND"));
    }

    private Artwork artwork() {
        return Artwork.createDraft(artworkId, artistId, "Artist", "Original title", "Oil", "10 x 10 cm",
                2020, LocalDate.of(2020, 3, 2), new BigDecimal("100"), null, "Description", "/image.jpg",
                false, Set.of("original"));
    }
}
