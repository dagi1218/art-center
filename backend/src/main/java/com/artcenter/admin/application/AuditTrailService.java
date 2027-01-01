package com.artcenter.admin.application;

import com.artcenter.admin.domain.AuditLogEntry;
import com.artcenter.admin.infrastructure.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Persists immutable audit trail records on behalf of platform modules.
 */
@Service
public class AuditTrailService implements AuditTrailPort {

    private final AuditLogRepository auditLogRepository;

    public AuditTrailService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    @Transactional
    public void record(
            UUID actorId,
            String action,
            String targetType,
            String targetId,
            String previousState,
            String newState,
            String reason
    ) {
        auditLogRepository.save(new AuditLogEntry(
                UUID.randomUUID(),
                actorId,
                action,
                targetType,
                targetId,
                previousState,
                newState,
                reason
        ));
    }
}
