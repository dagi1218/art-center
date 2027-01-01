package com.artcenter.common.idempotency.application;

/**
 * Result of an idempotent operation.
 *
 * @param status HTTP status of the original operation
 * @param body response body
 * @param replayed whether this result was retrieved from a previous request
 */
public record IdempotencyResult<T>(
        int status,
        T body,
        boolean replayed
) {
}