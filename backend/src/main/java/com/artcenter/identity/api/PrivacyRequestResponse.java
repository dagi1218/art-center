package com.artcenter.identity.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Status of a personal-data export, deletion, or anonymization request.
 */
public record PrivacyRequestResponse(
        UUID id,
        String requestType,
        String status,
        String outcome,
        List<String> retainedRecords,
        Instant createdAt,
        Instant completedAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) JsonNode exportBundle
) {
}
