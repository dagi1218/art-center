package com.artcenter.admin.application;

import java.util.UUID;

/**
 * Cross-module facade for writing immutable operational audit logs (ART-99).
 */
public interface AuditTrailPort {

    void record(
            UUID actorId,
            String action,
            String targetType,
            String targetId,
            String previousState,
            String newState,
            String reason
    );

    /**
     * Persists an audit record in its own transaction so a rejected security
     * attempt remains recorded after the caller's transaction rolls back.
     */
    void recordCommitted(
            UUID actorId,
            String action,
            String targetType,
            String targetId,
            String previousState,
            String newState,
            String reason
    );
}
