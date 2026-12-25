package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.ArtistApplicationHistoryEntry;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistApplicationHistoryRepository;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/**
 * Admin review facade for approving/rejecting artist authorization applications (ART-28, FR-ART-003).
 * Lives in {@code identity.application} so {@code admin} never injects {@code identity.infrastructure}.
 */
@Service
public class ArtistApplicationReviewService {

    private static final String ARTIST_ROLE = "ARTIST";
    private static final String ACTIVE_STATE = "ACTIVE";

    private final CurrentUserPort currentUserPort;
    private final ArtistApplicationRepository applicationRepository;
    private final ArtistApplicationHistoryRepository historyRepository;
    private final UserRoleRepository userRoleRepository;
    private final AuditTrailPort auditTrailPort;
    private final ApplicationEventPublisher eventPublisher;

    public ArtistApplicationReviewService(
            CurrentUserPort currentUserPort,
            ArtistApplicationRepository applicationRepository,
            ArtistApplicationHistoryRepository historyRepository,
            UserRoleRepository userRoleRepository,
            AuditTrailPort auditTrailPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserPort = currentUserPort;
        this.applicationRepository = applicationRepository;
        this.historyRepository = historyRepository;
        this.userRoleRepository = userRoleRepository;
        this.auditTrailPort = auditTrailPort;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public Page<ArtistApplicationResponse> listApplications(String statusFilter, int page, int size) {
        requireAdmin();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "submittedAt"));

        Page<ArtistApplication> results;
        if (statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter)) {
            results = applicationRepository.findAll(pageable);
        } else {
            ApplicationStatus parsed = parseStatus(statusFilter);
            results = applicationRepository.findByStatus(parsed, pageable);
        }
        return results.map(ArtistApplicationResponse::from);
    }

    @Transactional
    public ArtistApplicationResponse decide(UUID applicationId, String decisionRaw, String reasonRaw) {
        AuthenticatedUserSummary admin = requireAdmin();

        ArtistApplication application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "APPLICATION_NOT_FOUND",
                        "Artist application was not found."
                ));

        if (application.getStatus() != ApplicationStatus.PENDING) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "APPLICATION_ALREADY_DECIDED",
                    "Only pending artist applications can be approved or rejected."
            );
        }

        String decision = decisionRaw == null ? "" : decisionRaw.trim().toUpperCase(Locale.ROOT);
        String reason = reasonRaw == null ? null : reasonRaw.trim();
        if (reason != null && reason.isEmpty()) {
            reason = null;
        }

        if ("APPROVE".equals(decision)) {
            application.approve(admin.id(), reason);
            grantArtistRole(application.getApplicantId());
        } else if ("REJECT".equals(decision)) {
            if (reason == null || reason.length() < 5) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "REJECTION_REASON_REQUIRED",
                        "A rejection reason of at least 5 characters is required."
                );
            }
            application.reject(admin.id(), reason);
        } else {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DECISION",
                    "Decision must be APPROVE or REJECT."
            );
        }

        ArtistApplication saved = applicationRepository.save(application);
        String action = saved.getStatus().name();

        historyRepository.save(new ArtistApplicationHistoryEntry(
                UUID.randomUUID(),
                saved.getId(),
                admin.id(),
                action,
                ApplicationStatus.PENDING.name(),
                action,
                saved.getReviewerNote()
        ));

        auditTrailPort.record(
                admin.id(),
                "ARTIST_APPLICATION_" + action,
                "artist_application",
                saved.getId().toString(),
                ApplicationStatus.PENDING.name(),
                action,
                saved.getReviewerNote()
        );

        eventPublisher.publishEvent(new ArtistApplicationDecisionEvent(
                saved.getId(),
                saved.getApplicantId(),
                admin.id(),
                saved.getDisplayName(),
                saved.getStatus(),
                saved.getReviewerNote(),
                saved.getReviewedAt()
        ));

        return ArtistApplicationResponse.from(saved);
    }

    private void grantArtistRole(UUID applicantId) {
        UserRole existing = userRoleRepository.findByUserIdAndRoleType(applicantId, ARTIST_ROLE).orElse(null);
        if (existing == null) {
            userRoleRepository.save(new UserRole(UUID.randomUUID(), applicantId, ARTIST_ROLE, ACTIVE_STATE));
        } else if (!ACTIVE_STATE.equals(existing.getAuthorizationState())) {
            existing.activate();
            userRoleRepository.save(existing);
        }
    }

    private ApplicationStatus parseStatus(String raw) {
        try {
            return ApplicationStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_STATUS_FILTER",
                    "Status must be ALL, PENDING, APPROVED, or REJECTED."
            );
        }
    }

    private AuthenticatedUserSummary requireAdmin() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ADMIN_REQUIRED",
                    "Administrator authorization is required to review artist applications."
            );
        }
        return user;
    }
}
