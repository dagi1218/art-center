package com.artcenter.sales.infrastructure;

import com.artcenter.sales.application.CommercialTransactionLookupPort;
import com.artcenter.sales.domain.CommercialTransaction;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class CommercialTransactionLookupAdapter implements CommercialTransactionLookupPort {

    private final CommercialTransactionRepository repository;

    public CommercialTransactionLookupAdapter(CommercialTransactionRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<CommercialTransaction> findByIdForUpdate(UUID transactionId) {
        return repository.findByIdForUpdate(transactionId);
    }
}
