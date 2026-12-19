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
}
