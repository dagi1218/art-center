package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.InstitutionVerificationHistoryResponse;
import com.artcenter.identity.api.InstitutionVerificationRequest;
import com.artcenter.identity.api.InstitutionVerificationSummaryResponse;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.InstitutionRepresentative;
import com.artcenter.identity.domain.InstitutionVerificationHistoryEntry;
import com.artcenter.identity.domain.VerificationStatus;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.InstitutionRepresentativeRepository;
import com.artcenter.identity.infrastructure.InstitutionVerificationHistoryRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Institutional verification submission and admin review workflow (ART-68, FR-GOV-004).
 */
@Service
public class InstitutionVerificationService {

    private final CurrentUserPort currentUserPort;
    private final InstitutionRepository institutionRepository;
    private final InstitutionRepresentativeRepository representativeRepository;
    private final InstitutionVerificationHistoryRepository historyRepository;
    private final AuditTrailPort auditTrailPort;
    private final ApplicationEventPublisher eventPublisher;

    public InstitutionVerificationService(
            CurrentUserPort currentUserPort,
            InstitutionRepository institutionRepository,
            InstitutionRepresentativeRepository representativeRepository,
            InstitutionVerificationHistoryRepository historyRepository,
            AuditTrailPort auditTrailPort,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserPort = currentUserPort;
        this.institutionRepository = institutionRepository;
        this.representativeRepository = representativeRepository;
        this.historyRepository = historyRepository;
        this.auditTrailPort = auditTrailPort;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public InstitutionVerificationSummaryResponse submitVerification(
            UUID institutionId,
            InstitutionVerificationRequest request
    ) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        Institution institution = requireInstitution(institutionId);

        boolean canSubmit = user.hasRole("ADMIN") || (user.hasRole("INSTITUTION_REP") && representativeRepository
                .findByInstitutionIdAndUserIdAndStatus(institutionId, user.id(), "ACTIVE")
                .map(InstitutionRepresentative::canEditProfile)
                .orElse(false));
        if (!canSubmit) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INSTITUTION_FORBIDDEN",
                    "Only an authorized representative for this institution can submit verification materials."
            );
        }

        List<String> urls = normalizeUrls(request.supportingUrls());
        String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
        VerificationStatus previous = institution.getVerificationStatus();

        institution.submitVerification(urls, note);
        Institution saved = institutionRepository.save(institution);

        historyRepository.save(new InstitutionVerificationHistoryEntry(
                UUID.randomUUID(),
                saved.getId(),
                user.id(),
                "SUBMITTED",
                previous.name(),
                saved.getVerificationStatus().name(),
                note
        ));

        auditTrailPort.record(
                user.id(),
                "INSTITUTION_VERIFICATION_SUBMITTED",
                "institution",
                saved.getId().toString(),
                previous.name(),
                saved.getVerificationStatus().name(),
                note == null ? "Supporting materials submitted for verification." : note
        );

        return InstitutionVerificationSummaryResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<InstitutionVerificationSummaryResponse> listForReview(String statusFilter, int page, int size) {
        requireAdmin();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "updatedAt"));
        if (statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter)) {
            return institutionRepository.findAll(pageable).map(InstitutionVerificationSummaryResponse::from);
        }
        try {
            VerificationStatus status = VerificationStatus.valueOf(statusFilter.trim().toUpperCase(Locale.ROOT));
            return institutionRepository.findByVerificationStatus(status, pageable)
                    .map(InstitutionVerificationSummaryResponse::from);
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_STATUS_FILTER",
                    "Status must be ALL, UNVERIFIED, PENDING, VERIFIED, or REVOKED."
            );
        }
    }

    @Transactional
    public InstitutionVerificationSummaryResponse decide(UUID institutionId, String decisionRaw, String reasonRaw) {
        AuthenticatedUserSummary admin = requireAdmin();
        Institution institution = requireInstitution(institutionId);

        if (institution.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "VERIFICATION_NOT_PENDING",
                    "Only institutions with a PENDING verification request can be approved or rejected."
            );
        }

        String decision = decisionRaw == null ? "" : decisionRaw.trim().toUpperCase(Locale.ROOT);
        String reason = reasonRaw == null || reasonRaw.isBlank() ? null : reasonRaw.trim();
        VerificationStatus previous = institution.getVerificationStatus();
        String action;

        if ("APPROVE".equals(decision)) {
            String effectiveReason = reason == null ? "Institutional verification approved." : reason;
            institution.approveVerification(admin.id(), effectiveReason);
            action = "APPROVED";
        } else if ("REJECT".equals(decision)) {
            if (reason == null || reason.length() < 5) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "REJECTION_REASON_REQUIRED",
                        "A rejection reason of at least 5 characters is required."
                );
            }
            institution.rejectVerification(admin.id(), reason);
            action = "REJECTED";
        } else {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DECISION",
                    "Decision must be APPROVE or REJECT."
            );
        }

        Institution saved = institutionRepository.save(institution);

        historyRepository.save(new InstitutionVerificationHistoryEntry(
                UUID.randomUUID(),
                saved.getId(),
                admin.id(),
                action,
                previous.name(),
                saved.getVerificationStatus().name(),
                saved.getVerificationNote()
        ));

        auditTrailPort.record(
                admin.id(),
                "INSTITUTION_VERIFICATION_" + action,
                "institution",
                saved.getId().toString(),
                previous.name(),
                saved.getVerificationStatus().name(),
                saved.getVerificationNote()
        );

        Set<UUID> recipients = new LinkedHashSet<>();
        recipients.add(saved.getCreatedById());
        representativeRepository.findAllByInstitutionIdAndStatus(saved.getId(), "ACTIVE")
                .forEach(rep -> recipients.add(rep.getUserId()));

        eventPublisher.publishEvent(new InstitutionVerificationDecisionEvent(
                saved.getId(),
                saved.getName(),
                recipients,
                admin.id(),
                saved.getVerificationStatus(),
                action,
                saved.getVerificationNote(),
                saved.getVerifiedAt()
        ));

        return InstitutionVerificationSummaryResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<InstitutionVerificationHistoryResponse> getHistory(UUID institutionId) {
        requireAdmin();
        requireInstitution(institutionId);
        return historyRepository.findAllByInstitutionIdOrderByCreatedAtDesc(institutionId)
                .stream()
                .map(InstitutionVerificationHistoryResponse::from)
                .toList();
    }

    private Institution requireInstitution(UUID institutionId) {
        return institutionRepository.findById(institutionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "INSTITUTION_NOT_FOUND",
                        "Institutional profile was not found."
                ));
    }

    private List<String> normalizeUrls(List<String> rawUrls) {
        List<String> cleaned = rawUrls.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (cleaned.isEmpty()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "SUPPORTING_DOCUMENTS_REQUIRED",
                    "At least one supporting document URL or uploaded path is required."
            );
        }
        for (String url : cleaned) {
            if (url.startsWith("/")) {
                continue;
            }
            try {
                URI uri = URI.create(url);
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if ((!"http".equals(scheme) && !"https".equals(scheme)) || uri.getHost() == null) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_SUPPORTING_URL",
                            "Supporting URLs must be valid http(s) links or uploaded asset paths."
                    );
                }
            } catch (IllegalArgumentException ex) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_SUPPORTING_URL",
                        "Supporting URLs must be valid http(s) links or uploaded asset paths."
                    );
            }
        }
        return cleaned;
    }

    private AuthenticatedUserSummary requireAdmin() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ADMIN_REQUIRED",
                    "Administrator authorization is required to review institutional verification requests."
            );
        }
        return user;
    }
}
