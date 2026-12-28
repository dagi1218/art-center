package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ArtworkVisibilityPolicyTest {

    private final ArtworkVisibilityPolicy policy = new ArtworkVisibilityPolicy();
    private final UUID artistId = UUID.randomUUID();

    @Test
    void publicPublishedArtworkIsDiscoverableAndDirectlyAccessible() {
        Artwork artwork = published(Visibility.PUBLIC);
        assertThat(policy.isDiscoverable(artwork)).isTrue();
        assertThat(policy.isDirectlyAccessible(artwork)).isTrue();
        assertThat(policy.canView(artwork, Optional.empty())).isTrue();
    }

    @Test
    void unlistedPublishedArtworkIsHiddenFromDiscoveryButOpenToDirectAccess() {
        Artwork artwork = published(Visibility.UNLISTED);
        assertThat(policy.isDiscoverable(artwork)).isFalse();
        assertThat(policy.isDirectlyAccessible(artwork)).isTrue();
        assertThat(policy.canView(artwork, Optional.empty())).isTrue();
    }

    @Test
    void draftPrivateArchivedAndRestrictedArtworksAreHiddenFromAnonymousCallers() {
        Artwork draft = draft();
        Artwork archived = published(Visibility.PUBLIC);
        archived.archive();
        Artwork restricted = published(Visibility.PUBLIC);
        restricted.setAdministrativeRestriction(true, "Policy review");
        Artwork moderated = published(Visibility.PUBLIC);
        moderated.restrictForModeration();

        assertThat(policy.canView(draft, Optional.empty())).isFalse();
        assertThat(policy.canView(archived, Optional.empty())).isFalse();
        assertThat(policy.canView(restricted, Optional.empty())).isFalse();
        assertThat(policy.canView(moderated, Optional.empty())).isFalse();
        assertThat(policy.isDiscoverable(restricted)).isFalse();
    }

    @Test
    void ownerAndAdminCanViewHiddenArtworks() {
        Artwork draft = draft();
        AuthenticatedUserSummary owner = user(artistId, Set.of("ARTIST"));
        AuthenticatedUserSummary admin = user(UUID.randomUUID(), Set.of("ADMIN"));
        AuthenticatedUserSummary stranger = user(UUID.randomUUID(), Set.of("BUYER"));

        assertThat(policy.canView(draft, Optional.of(owner))).isTrue();
        assertThat(policy.canView(draft, Optional.of(admin))).isTrue();
        assertThat(policy.canView(draft, Optional.of(stranger))).isFalse();
    }

    private Artwork published(Visibility visibility) {
        Artwork artwork = draft();
        artwork.publish(visibility);
        return artwork;
    }

    private Artwork draft() {
        return Artwork.createDraft(
                UUID.randomUUID(),
                artistId,
                "Artist",
                "Title",
                "Oil",
                "10 x 10 cm",
                2024,
                LocalDate.of(2024, 1, 1),
                new BigDecimal("100"),
                null,
                "Description",
                "/image.jpg",
                true,
                Set.of()
        );
    }

    private AuthenticatedUserSummary user(UUID id, Set<String> roles) {
        return new AuthenticatedUserSummary(id, "user@example.com", true, true, "ACTIVE", roles);
    }
}
