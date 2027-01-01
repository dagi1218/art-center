package com.artcenter.artwork.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ArtworkTest {

    @Test
    void createDraftSetsLockedStateAndAllFields() {
        UUID id = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();

        Artwork artwork = Artwork.createDraft(
                id, artistId, "Selamawit Tadesse", "Sunrise", "Oil", "60 x 80 cm",
                2024, LocalDate.of(2024, 5, 1), new BigDecimal("48000"),
                "Painting", "A study of light.", "/images/artworks/art-01.jpg",
                true, Set.of("abstract", "dusk"));

        assertThat(artwork.getId()).isEqualTo(id);
        assertThat(artwork.getArtistId()).isEqualTo(artistId);
        assertThat(artwork.getLifecycleState()).isEqualTo(LifecycleState.DRAFT);
        assertThat(artwork.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(artwork.getCommercialStatus()).isEqualTo("Available");
        assertThat(artwork.getYearCreated()).isEqualTo(2024);
        assertThat(artwork.getCreationDate()).isEqualTo(LocalDate.of(2024, 5, 1));
        assertThat(artwork.getTags()).containsExactlyInAnyOrder("abstract", "dusk");
        assertThat(artwork.isAuthenticityConfirmed()).isTrue();
        assertThatCode(artwork::ensurePrivateDraftInvariant).doesNotThrowAnyException();
    }

    @Test
    void createDraftWithoutDateOrTagsIsValid() {
        Artwork artwork = Artwork.createDraft(
                UUID.randomUUID(), UUID.randomUUID(), "Name", "Title", "Oil", "10 x 10 cm",
                2024, null, new BigDecimal("100"), null, null, "/images/artworks/art-01.jpg",
                false, Set.of());

        assertThat(artwork.getCreationDate()).isNull();
        assertThat(artwork.getTags()).isEmpty();
        assertThat(artwork.isAuthenticityConfirmed()).isFalse();
    }

    @Test
    void art27PrivateDraftFactoryHasNoCreationDateOrTags() {
        Artwork artwork = Artwork.createPrivateDraft(
                UUID.randomUUID(), UUID.randomUUID(), "Name", "Title", "Oil", "10 x 10 cm",
                2024, new BigDecimal("100"), null, null, "/images/artworks/art-01.jpg", false);

        assertThat(artwork.getCreationDate()).isNull();
        assertThat(artwork.getTags()).isEmpty();
        assertThat(artwork.getLifecycleState()).isEqualTo(LifecycleState.DRAFT);
        assertThat(artwork.getVisibility()).isEqualTo(Visibility.PRIVATE);
    }
        @Test
    void createDraftStoresTagsExactlyAsSuppliedWithoutNormalization() {
        Artwork artwork = Artwork.createDraft(
                UUID.randomUUID(), UUID.randomUUID(), "Name", "Title", "Oil", "10 x 10 cm",
                2024, null, new BigDecimal("100"), null, null, "/images/artworks/art-01.jpg",
                false, Set.of("Abstract", "abstract", " dusk "));

        assertThat(artwork.getTags())
                .containsExactlyInAnyOrder("Abstract", "abstract", " dusk ");
    }

    @Test
    void updatePrivateDraftDoesNotTouchCreationDateOrTags() {
        Artwork artwork = Artwork.createDraft(
                UUID.randomUUID(), UUID.randomUUID(), "Name", "Title", "Oil", "10 x 10 cm",
                2024, LocalDate.of(2024, 5, 1), new BigDecimal("100"),
                "Painting", "Desc", "/images/artworks/art-01.jpg",
                false, Set.of("abstract", "dusk"));

        artwork.updatePrivateDraft(
                "Name", "New Title", "Acrylic", "20 x 20 cm", 2025,
                new BigDecimal("200"), "Painting", "New Desc",
                "/images/artworks/art-01.jpg", true);

        assertThat(artwork.getCreationDate()).isEqualTo(LocalDate.of(2024, 5, 1));
        assertThat(artwork.getTags()).containsExactlyInAnyOrder("abstract", "dusk");
        assertThatCode(artwork::ensurePrivateDraftInvariant).doesNotThrowAnyException();
    }

    @Test
    void restrictForModerationMarksArtworkRestrictedAndPrivate() {
        Artwork artwork = Artwork.createDraft(
                UUID.randomUUID(), UUID.randomUUID(), "Artist", "Sunrise", "Oil",
                "60 x 80 cm", 2024, null, new BigDecimal("48000"),
                "Painting", "Description", "/images/artworks/art-01.jpg",
                true, Set.of());

        artwork.restrictForModeration();

        assertThat(artwork.isModerationRestricted()).isTrue();
        assertThat(artwork.getVisibility()).isEqualTo(Visibility.PRIVATE);
    }

    @Test
    void restrictForModerationIsIdempotent() {
        Artwork artwork = Artwork.createDraft(
                UUID.randomUUID(), UUID.randomUUID(), "Artist", "Sunrise", "Oil",
                "60 x 80 cm", 2024, null, new BigDecimal("48000"),
                "Painting", "Description", "/images/artworks/art-01.jpg",
                true, Set.of());

        artwork.restrictForModeration();
        artwork.restrictForModeration();

        assertThat(artwork.isModerationRestricted()).isTrue();
        assertThat(artwork.getVisibility()).isEqualTo(Visibility.PRIVATE);
    }
}