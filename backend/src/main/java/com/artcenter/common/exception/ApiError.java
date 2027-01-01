package com.artcenter.common.exception;

import java.time.Instant;
import java.util.Map;

/**
 * Uniform error response payload aligned with docs/api/openapi.yaml.
 */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        Map<String, String> fieldErrors,
        String correlationId
) {
}
