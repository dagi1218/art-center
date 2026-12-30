package com.artcenter.admin.application;

import com.artcenter.admin.api.AuditLogPageResponse;
import com.artcenter.admin.api.AuditLogResponse;
import com.artcenter.admin.infrastructure.AuditLogRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuditLogRepository auditLogRepository;
    private final CurrentUserPort currentUserPort;

    public AuditLogQueryService(AuditLogRepository auditLogRepository, CurrentUserPort currentUserPort) {
        this.auditLogRepository = auditLogRepository;
        this.currentUserPort = currentUserPort;
    }

    @Transactional(readOnly = true)
    public AuditLogPageResponse search(String targetType, int page, int size) {
        AuthenticatedUserSummary reviewer = currentUserPort.requireCurrentUser();
        if (!reviewer.hasRole("ADMIN")) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED",
                    "Administrator access is required to review audit records.");
        }
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_PAGE",
                    "Page must be non-negative and size must be between 1 and 100.");
        }

        String normalizedType = targetType == null || targetType.isBlank() ? null : targetType.trim();
        var pageable = PageRequest.of(page, size);
        var results = normalizedType == null
                ? auditLogRepository.findAllByOrderByCreatedAtDescIdDesc(pageable)
                : auditLogRepository.findAllByTargetTypeOrderByCreatedAtDescIdDesc(normalizedType, pageable);
        return AuditLogPageResponse.from(results.map(AuditLogResponse::from));
    }
}
