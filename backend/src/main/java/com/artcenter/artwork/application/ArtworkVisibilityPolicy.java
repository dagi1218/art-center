package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Shared ART-98 visibility rules for artwork discovery, direct access, and media.
 */
@Component
public class ArtworkVisibilityPolicy {

    public boolean isDiscoverable(Artwork artwork) {
        return artwork.getLifecycleState() == LifecycleState.PUBLISHED
                && artwork.getVisibility() == Visibility.PUBLIC
                && !isRestricted(artwork);
    }

    public boolean isDirectlyAccessible(Artwork artwork) {
        return artwork.getLifecycleState() == LifecycleState.PUBLISHED
                && (artwork.getVisibility() == Visibility.PUBLIC || artwork.getVisibility() == Visibility.UNLISTED)
                && !isRestricted(artwork);
    }

    public boolean canView(Artwork artwork, Optional<AuthenticatedUserSummary> caller) {
        return isDirectlyAccessible(artwork) || isOwnerOrAdmin(artwork, caller);
    }

    public boolean isOwnerOrAdmin(Artwork artwork, Optional<AuthenticatedUserSummary> caller) {
        return caller.isPresent()
                && (artwork.getArtistId().equals(caller.get().id()) || caller.get().hasRole("ADMIN"));
    }

    public boolean isRestricted(Artwork artwork) {
        return artwork.isModerationRestricted() || artwork.isAdministrativelyRestricted();
    }
}
