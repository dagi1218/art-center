package com.artcenter.sales.application;

import java.util.UUID;

/** Cross-module query for active direct-sale commitments on an artwork. */
public interface SalesCommitmentPort {
    boolean hasActiveReservation(UUID artworkId);
}