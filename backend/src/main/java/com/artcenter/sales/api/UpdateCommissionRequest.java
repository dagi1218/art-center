package com.artcenter.sales.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateCommissionRequest(
        @NotNull
        Action action,

        @DecimalMin("100.00")
        BigDecimal proposedPriceEtb,

        @Size(max = 1000)
        String progressNote,

        @Size(max = 1000)
        String cancellationReason
) {
    public enum Action {
        PROPOSE_TERMS,
        ACCEPT,
        DECLINE,
        UPDATE_PROGRESS,
        REQUEST_CANCELLATION,
        ACCEPT_CANCELLATION,
        REJECT_CANCELLATION,
        MARK_COMPLETED,
        CONFIRM_COMPLETION
    }
}
