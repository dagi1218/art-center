package com.artcenter.identity.application;

import java.util.UUID;

/** Checks active approved artist authorization for exhibition invitations. */
public interface ActiveArtistPort {
    boolean isActiveArtist(UUID userId);
}
