package com.artcenter.identity.api;

import com.artcenter.identity.domain.CommissionRateItem;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * API representation of an optional informational commission rate item (ART-116).
 */
public record CommissionRateDto(
        @NotBlank(message = "Rate category is required.")
        @Size(max = 80, message = "Rate category must not exceed 80 characters.")
        String category,

        @NotNull(message = "Starting price is required.")
        @DecimalMin(value = "0.0", inclusive = true, message = "Starting price cannot be negative.")
        BigDecimal startingPriceEtb,

        @Size(max = 60, message = "Unit must not exceed 60 characters.")
        String unit,

        @Size(max = 80, message = "Turnaround estimate must not exceed 80 characters.")
        String turnaroundEstimate,

        @Size(max = 500, message = "Notes must not exceed 500 characters.")
        String notes
) {
    public static CommissionRateDto from(CommissionRateItem item) {
        return new CommissionRateDto(
                item.category(),
                item.startingPriceEtb(),
                item.unit(),
                item.turnaroundEstimate(),
                item.notes()
        );
    }

    public CommissionRateItem toDomain() {
        return new CommissionRateItem(
                category.trim(),
                startingPriceEtb,
                unit == null || unit.isBlank() ? null : unit.trim(),
                turnaroundEstimate == null || turnaroundEstimate.isBlank() ? null : turnaroundEstimate.trim(),
                notes == null || notes.isBlank() ? null : notes.trim()
        );
    }
}
