package com.artcenter.sales.api;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;
public record CreateCommercialTransactionRequest(@NotNull SourceType sourceType, @NotNull UUID sourceId,
        @DecimalMin(value="0.01") @Digits(integer=12, fraction=2) BigDecimal paymentAmountEtb,
        @Size(max=80) String paymentMethod, @Size(max=200) String paymentReference) {
    public enum SourceType { DIRECT_SALE, COMMISSION }
}
