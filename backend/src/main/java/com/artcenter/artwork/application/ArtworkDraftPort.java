package com.artcenter.artwork.application;

import java.util.List;
import java.util.UUID;

/**
 * Port exposed by the artwork module so identity/onboarding can manage
 * private staged drafts without accessing artwork repositories directly.
 */
public interface ArtworkDraftPort {
    List<ArtworkDraftView> findPrivateDraftsByArtist(UUID artistId);

    ArtworkDraftView createPrivateDraft(CreatePrivateDraftCommand command);

    ArtworkDraftView updatePrivateDraft(UpdatePrivateDraftCommand command);

    void deletePrivateDraft(UUID draftId, UUID artistId);
}
