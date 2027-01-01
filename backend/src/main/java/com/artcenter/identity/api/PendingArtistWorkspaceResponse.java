package com.artcenter.identity.api;

import com.artcenter.artwork.application.ArtworkDraftView;

import java.util.List;

/**
 * Pending artist workspace response combining the pending application and private drafts (ART-27).
 */
public record PendingArtistWorkspaceResponse(
        ArtistApplicationResponse application,
        List<ArtworkDraftView> privateDrafts,
        boolean publishingAllowed,
        boolean adminView
) {
}
