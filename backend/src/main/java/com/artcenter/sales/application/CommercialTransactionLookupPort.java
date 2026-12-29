package com.artcenter.sales.application;

import com.artcenter.sales.domain.CommercialTransaction;

import java.util.Optional;
import java.util.UUID;

/**
 * Port exposing locked commercial transaction lookups to trust reviews without cross-module repo imports.
 */
public interface CommercialTransactionLookupPort {
    Optional<CommercialTransaction> findByIdForUpdate(UUID transactionId);
}
