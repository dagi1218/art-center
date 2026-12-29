package com.artcenter.identity.application;

import java.util.UUID;

/** Checks active curator authorization for exhibition selection decisions. */
public interface ActiveCuratorPort {
    boolean isActiveCurator(UUID userId);
}
