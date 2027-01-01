package com.artcenter.common.idempotency.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class IdempotencyService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public IdempotencyService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    private static final RowMapper<StoredOperation> ROW_MAPPER =
            (rs, rowNum) -> new StoredOperation(
                    rs.getObject("actor_id", UUID.class),
                    rs.getString("request_hash"),
                    rs.getString("processing_status"),
                    (Integer) rs.getObject("response_status"),
                    rs.getString("response_body")
            );

    /**
     * Executes an operation once per actor, key, and operation.
     * The reservation, business changes, and stored response
     * participate in the same database transaction.
     */
    @Transactional(rollbackFor = Exception.class)
    public <T> IdempotencyResult<T> execute(
            UUID actorId,
            String operation,
            UUID idempotencyKey,
            Object request,
            int successStatus,
            Class<T> responseType,
            Supplier<T> action
    ) {

        validateArguments(
                actorId,
                operation,
                idempotencyKey,
                responseType,
                action,
                successStatus
        );

        String key = idempotencyKey.toString();
        String requestHash = calculateHash(request);

        // Atomically reserve the key.
        // A concurrent request with the same key will wait
        // for the current transaction to finish.
        int inserted = jdbcTemplate.update("""
                INSERT INTO idempotency_keys (
                    id,
                    idempotency_key,
                    actor_id,
                    operation,
                    request_hash,
                    processing_status
                )
                VALUES (?, ?, ?, ?, ?, 'PROCESSING')
                ON CONFLICT (idempotency_key, operation)
                DO NOTHING
                """,
                UUID.randomUUID(),
                key,
                actorId,
                operation,
                requestHash
        );

        // Retrieve and lock the existing or newly created record.
        StoredOperation stored = jdbcTemplate.queryForObject(
                """
                SELECT actor_id,
                       request_hash,
                       processing_status,
                       response_status,
                       response_body
                FROM idempotency_keys
                WHERE idempotency_key = ?
                  AND operation = ?
                FOR UPDATE
                """,
                ROW_MAPPER,
                key,
                operation
        );

        if (stored == null) {
            throw new IllegalStateException(
                    "Idempotency record could not be retrieved."
            );
        }

        // A key cannot be reused by another actor.
        if (!Objects.equals(actorId, stored.actorId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Idempotency key belongs to another actor."
            );
        }

        // The same key must represent the same request.
        if (!Objects.equals(requestHash, stored.requestHash())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Idempotency key was reused with a different request."
            );
        }

        // Return the original response for a completed operation.
        if (inserted == 0) {

            if ("COMPLETED".equals(stored.processingStatus())) {

                if (stored.responseStatus() == null ||
                        stored.responseBody() == null) {
                    throw new IllegalStateException(
                            "Completed idempotency record has no stored response."
                    );
                }

                return new IdempotencyResult<>(
                        stored.responseStatus(),
                        deserialize(stored.responseBody(), responseType),
                        true
                );
            }

            // A committed PROCESSING record should not normally occur
            // because reservation and completion share one transaction.
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This operation is already being processed."
            );
        }

        // Execute the actual business operation.
        T result = action.get();

        // Serialize and persist its response.
        String responseBody = serialize(result);

        int updated = jdbcTemplate.update(
                """
                UPDATE idempotency_keys
                SET response_status = ?,
                    response_body = ?,
                    processing_status = 'COMPLETED',
                    completed_at = NOW()
                WHERE idempotency_key = ?
                  AND operation = ?
                  AND actor_id = ?
                  AND processing_status = 'PROCESSING'
                """,
                successStatus,
                responseBody,
                key,
                operation,
                actorId
        );

        if (updated != 1) {
            throw new IllegalStateException(
                    "Could not complete idempotency record."
            );
        }

        return new IdempotencyResult<>(
                successStatus,
                result,
                false
        );
    }

    private void validateArguments(
            UUID actorId,
            String operation,
            UUID key,
            Class<?> responseType,
            Supplier<?> action,
            int successStatus
    ) {
        if (actorId == null ||
                operation == null || operation.isBlank() ||
                key == null ||
                responseType == null ||
                action == null ||
                successStatus < 200 || successStatus >= 300) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid idempotency operation parameters."
            );
        }
    }

    private String calculateHash(Object request) {
        try {
            byte[] requestBytes = objectMapper.writeValueAsBytes(request);

            byte[] digest = MessageDigest
                    .getInstance("SHA-256")
                    .digest(requestBytes);

            return java.util.HexFormat.of().formatHex(digest);

        } catch (JsonProcessingException |
                 NoSuchAlgorithmException ex) {

            throw new IllegalStateException(
                    "Could not calculate request fingerprint.",
                    ex
            );
        }
    }

    private String serialize(Object response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(
                    "Could not serialize operation response.",
                    ex
            );
        }
    }

    private <T> T deserialize(String body, Class<T> responseType) {
        try {
            return objectMapper.readValue(body, responseType);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(
                    "Could not deserialize stored operation response.",
                    ex
            );
        }
    }

    private record StoredOperation(
            UUID actorId,
            String requestHash,
            String processingStatus,
            Integer responseStatus,
            String responseBody
    ) {
    }
}
