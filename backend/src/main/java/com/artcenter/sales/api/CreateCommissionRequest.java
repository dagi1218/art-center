package com.artcenter.sales.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CreateCommissionRequest(
        @NotNull UUID artistId,

        @NotBlank
        @Size(min = 20, max = 2000)
        String brief,

        @NotNull
        @DecimalMin("100.00")
        BigDecimal budgetEtb,

        LocalDate targetDate
) {
}
