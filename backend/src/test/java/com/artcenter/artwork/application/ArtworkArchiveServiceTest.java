package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.auction.application.AuctionService;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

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
class ArtworkArchiveServiceTest {
    private final UUID ownerId = UUID.randomUUID();
    private final UUID artworkId = UUID.randomUUID();
    @Mock private ArtworkRepository artworks;
    @Mock private AuctionService auctionService;
    @Mock private CurrentUserPort currentUser;
    @Mock private AuditTrailPort auditTrail;
    private ArtworkArchiveService service;

    @BeforeEach
    void setUp() {
        service = new ArtworkArchiveService(artworks, auctionService, currentUser, auditTrail);
        when(currentUser.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                ownerId, "artist@example.com", true, true, "ACTIVE", Set.of("ARTIST")));
    }

    @Test
    void archiveAndRestoreKeepMetadataMediaAndPreviousVisibility() {
        Artwork artwork = artwork();
        ReflectionTestUtils.setField(artwork, "lifecycleState", LifecycleState.PUBLISHED);
        ReflectionTestUtils.setField(artwork, "visibility", Visibility.UNLISTED);
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artworks.save(any(Artwork.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var archived = service.archive(artworkId);
        assertThat(archived.lifecycleState()).isEqualTo("ARCHIVED");
        assertThat(archived.title()).isEqualTo("Original title");
        assertThat(archived.imageUrl()).isEqualTo("/original.jpg");

        var restored = service.restore(artworkId);
        assertThat(restored.lifecycleState()).isEqualTo("PUBLISHED");
        assertThat(restored.visibility()).isEqualTo("UNLISTED");
        assertThat(restored.title()).isEqualTo("Original title");
        assertThat(restored.imageUrl()).isEqualTo("/original.jpg");
        verify(auditTrail).record(ownerId, "ARTWORK_ARCHIVED", "ARTWORK", artworkId.toString(),
                "PUBLISHED/UNLISTED", "ARCHIVED/UNLISTED", "Artist archived artwork.");
    }

    @Test
    void reservedArtworkCannotBeArchived() {
        Artwork artwork = artwork();
        ReflectionTestUtils.setField(artwork, "commercialStatus", "Reserved");
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));

        assertThatThrownBy(() -> service.archive(artworkId))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("ARTWORK_COMMERCIAL_COMMITMENT"));
        verify(artworks, never()).save(any(Artwork.class));
    }

    @Test
    void artworkWithActiveAuctionCannotBeArchived() {
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork()));
        when(auctionService.hasActiveCommitment(artworkId)).thenReturn(true);

        assertThatThrownBy(() -> service.archive(artworkId))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("ARTWORK_HAS_AUCTION_COMMITMENT"));
        verify(artworks, never()).save(any(Artwork.class));
    }

    private Artwork artwork() {
        return Artwork.createDraft(artworkId, ownerId, "Artist", "Original title", "Oil", "10 x 10 cm",
                2020, LocalDate.of(2020, 1, 1), new BigDecimal("100"), null, "Description", "/original.jpg",
                false, Set.of());
    }
}
