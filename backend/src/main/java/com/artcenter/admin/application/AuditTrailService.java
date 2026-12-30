package com.artcenter.admin.application;

import com.artcenter.admin.domain.AuditLogEntry;
import com.artcenter.admin.infrastructure.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Persists immutable audit trail records and strips credential material.
 */
@Service
public class AuditTrailService implements AuditTrailPort {

    private static final int ACTION_LIMIT = 100;
    private static final int TARGET_TYPE_LIMIT = 64;
    private static final int TARGET_ID_LIMIT = 128;
    private static final int TEXT_LIMIT = 2000;
    private static final Pattern LABELED_SECRET = Pattern.compile(
            "(?i)\\b(password|passwd|token|otp|secret|authorization|api[_-]?key|bearer)\\b\\s*[:=]\\s*\\S+"
    );
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");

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
        persist(actorId, action, targetType, targetId, previousState, newState, reason);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordCommitted(
            UUID actorId,
            String action,
            String targetType,
            String targetId,
            String previousState,
            String newState,
            String reason
    ) {
        persist(actorId, action, targetType, targetId, previousState, newState, reason);
    }

    private void persist(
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
                limit(sanitize(action), ACTION_LIMIT),
                limit(sanitize(targetType), TARGET_TYPE_LIMIT),
                limit(sanitize(targetId), TARGET_ID_LIMIT),
                limit(sanitize(previousState), TEXT_LIMIT),
                limit(sanitize(newState), TEXT_LIMIT),
                limit(sanitize(reason), TEXT_LIMIT)
        ));
    }

    static String sanitize(String value) {
        if (value == null) {
            return null;
        }
        String cleaned = LABELED_SECRET.matcher(value).replaceAll("$1=[redacted]");
        return JWT.matcher(cleaned).replaceAll("[redacted-token]");
    }

    private static String limit(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
