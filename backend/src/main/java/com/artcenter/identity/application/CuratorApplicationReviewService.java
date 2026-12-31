package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.CuratorApplicationHistoryResponse;
import com.artcenter.identity.api.CuratorApplicationResponse;
import com.artcenter.identity.api.CuratorProfileResponse;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.CuratorApplication;
import com.artcenter.identity.domain.CuratorApplicationHistoryEntry;
import com.artcenter.identity.domain.CuratorProfile;
import com.artcenter.identity.infrastructure.CuratorApplicationHistoryRepository;
import com.artcenter.identity.infrastructure.CuratorApplicationRepository;
import com.artcenter.identity.infrastructure.CuratorProfileRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Admin review service for curator authorization applications (ART-66, FR-GOV-002).
 * Approval grants the CURATOR role and creates the curator profile; rejection grants neither.
 */
@Service
public class CuratorApplicationReviewService {

    private static final String CURATOR_ROLE = "CURATOR";
    private static final String ACTIVE_STATE = "ACTIVE";

    private final CurrentUserPort currentUserPort;
    private final CuratorApplicationRepository applicationRepository;
    private final CuratorApplicationHistoryRepository historyRepository;
    private final CuratorProfileRepository curatorProfileRepository;
    private final RoleAssignmentService roleAssignmentService;
    private final AuditTrailPort auditTrailPort;
    private final ApplicationEventPublisher eventPublisher;
    private final ProfessionalCredentialBadgeService credentialBadgeService;

    public CuratorApplicationReviewService(
            CurrentUserPort currentUserPort,
            CuratorApplicationRepository applicationRepository,
            CuratorApplicationHistoryRepository historyRepository,
            CuratorProfileRepository curatorProfileRepository,
            RoleAssignmentService roleAssignmentService,
            AuditTrailPort auditTrailPort,
            ApplicationEventPublisher eventPublisher,
            ProfessionalCredentialBadgeService credentialBadgeService
    ) {
        this.currentUserPort = currentUserPort;
        this.applicationRepository = applicationRepository;
        this.historyRepository = historyRepository;
        this.curatorProfileRepository = curatorProfileRepository;
        this.roleAssignmentService = roleAssignmentService;
        this.auditTrailPort = auditTrailPort;
        this.eventPublisher = eventPublisher;
        this.credentialBadgeService = credentialBadgeService;
    }

    @Transactional
    public CuratorApplicationResponse decide(UUID applicationId, String decisionRaw, String reasonRaw) {
        AuthenticatedUserSummary admin = requireAdmin();

        CuratorApplication application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "CURATOR_APPLICATION_NOT_FOUND",
                        "Curator application was not found."
                ));

        if (application.getStatus() != ApplicationStatus.PENDING) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "APPLICATION_ALREADY_DECIDED",
                    "Only pending curator applications can be approved or rejected."
            );
        }

        String decision = decisionRaw == null ? "" : decisionRaw.trim().toUpperCase(Locale.ROOT);
        String reason = reasonRaw == null || reasonRaw.isBlank() ? null : reasonRaw.trim();

        if ("APPROVE".equals(decision)) {
            String effectiveReason = reason == null ? "Curator authorization approved." : reason;
            application.approve(admin.id(), effectiveReason);
            roleAssignmentService.assignRole(
                    application.getApplicantId(),
                    CURATOR_ROLE,
                    ACTIVE_STATE,
                    admin.id(),
                    effectiveReason
            );
            CuratorProfile profile = curatorProfileRepository.findById(application.getApplicantId())
                    .map(existing -> {
                        existing.updateFromApproval(
                                application.getCuratorialBio(),
                                application.getAffiliatedInstitution(),
                                application.getPortfolioUrls(),
                                admin.id()
                        );
                        return existing;
                    })
                    .orElseGet(() -> new CuratorProfile(
                            application.getApplicantId(),
                            application.getCuratorialBio(),
                            application.getAffiliatedInstitution(),
                            application.getPortfolioUrls(),
                            admin.id()
                    ));
            curatorProfileRepository.save(profile);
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

        CuratorApplication saved = applicationRepository.save(application);
        String action = saved.getStatus().name();

        historyRepository.save(new CuratorApplicationHistoryEntry(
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
                "CURATOR_APPLICATION_" + action,
                "curator_application",
                saved.getId().toString(),
                ApplicationStatus.PENDING.name(),
                action,
                saved.getReviewerNote()
        );

        eventPublisher.publishEvent(new CuratorApplicationDecisionEvent(
                saved.getId(),
                saved.getApplicantId(),
                admin.id(),
                saved.getStatus(),
                saved.getReviewerNote(),
                saved.getReviewedAt()
        ));

        return CuratorApplicationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<CuratorApplicationHistoryResponse> getHistory(UUID applicationId) {
        requireAdmin();
        if (!applicationRepository.existsById(applicationId)) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "CURATOR_APPLICATION_NOT_FOUND",
                    "Curator application was not found."
            );
        }
        return historyRepository.findAllByApplicationIdOrderByCreatedAtDesc(applicationId)
                .stream()
                .map(CuratorApplicationHistoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CuratorProfileResponse getPublicProfile(UUID userId) {
        List<com.artcenter.identity.api.ProfessionalCredentialBadgeResponse> badges = credentialBadgeService
                .forUser(userId).stream().filter(badge -> "CURATOR".equals(badge.category())).toList();
        if (badges.isEmpty()) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "CURATOR_PROFILE_NOT_FOUND",
                    "Authorized curator profile was not found."
            );
        }
        CuratorProfile profile = curatorProfileRepository.findById(userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "CURATOR_PROFILE_NOT_FOUND",
                        "Authorized curator profile was not found."
                ));
        return CuratorProfileResponse.from(profile, badges);
    }

    private AuthenticatedUserSummary requireAdmin() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ADMIN_REQUIRED",
                    "Administrator authorization is required to review curator applications."
            );
        }
        return user;
    }
}
