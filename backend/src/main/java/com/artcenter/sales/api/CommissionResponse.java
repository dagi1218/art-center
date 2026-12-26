package com.artcenter.sales.api;

import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.domain.CommissionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CommissionResponse(
        UUID id,
        UUID buyerId,
        UUID artistId,
        String brief,
        BigDecimal budgetEtb,
        LocalDate targetDate,
        CommissionStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static CommissionResponse from(CommissionRequest request) {
        return new CommissionResponse(
                request.getId(),
                request.getBuyerId(),
                request.getArtistId(),
                request.getBrief(),
                request.getBudgetEtb(),
                request.getTargetDate(),
                request.getStatus(),
                request.getCreatedAt(),
                request.getUpdatedAt()
        );
    }
}
