package com.artcenter.trust.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.ArtworkModerationPort;
import com.artcenter.common.ports.MessageModerationPort;
import com.artcenter.common.ports.AccountModerationPort;
import com.artcenter.common.ports.AuctionModerationPort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.trust.domain.ModerationAction;
import com.artcenter.trust.domain.Report;
import com.artcenter.trust.domain.ReportCategory;
import com.artcenter.trust.domain.ReportStatus;
import com.artcenter.trust.domain.ReportTargetType;
import com.artcenter.trust.domain.ModerationEnforcement;
import com.artcenter.trust.infrastructure.ModerationEnforcementRepository;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.trust.infrastructure.ReportRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ReportService {

    private static final int MAX_EXPLANATION_LENGTH = 2000;

    private final ReportRepository reportRepository;
    private final ReportTargetValidator reportTargetValidator;
    private final CurrentUserPort currentUserPort;
    private final AuditTrailPort auditTrailPort;
    private final MessageRepository messageRepository;
    private final ArtworkModerationPort artworkModerationPort;
    private final MessageModerationPort messageModerationPort;
    private final AccountModerationPort accountModerationPort;
    private final AuctionModerationPort auctionModerationPort;
    private final ModerationEnforcementRepository enforcementRepository;
    private final TransactionReviewService transactionReviewService;

    public ReportService(
            ReportRepository reportRepository,
            ReportTargetValidator reportTargetValidator,
            CurrentUserPort currentUserPort,
            AuditTrailPort auditTrailPort,
            MessageRepository messageRepository,
            ArtworkModerationPort artworkModerationPort,
            MessageModerationPort messageModerationPort,
            AccountModerationPort accountModerationPort,
            AuctionModerationPort auctionModerationPort,
            ModerationEnforcementRepository enforcementRepository,
            TransactionReviewService transactionReviewService
    ) {
        this.reportRepository = reportRepository;
        this.reportTargetValidator = reportTargetValidator;
        this.currentUserPort = currentUserPort;
        this.auditTrailPort = auditTrailPort;
        this.messageRepository = messageRepository;
        this.artworkModerationPort = artworkModerationPort;
        this.messageModerationPort = messageModerationPort;
        this.accountModerationPort = accountModerationPort;
        this.auctionModerationPort = auctionModerationPort;
        this.enforcementRepository = enforcementRepository;
        this.transactionReviewService = transactionReviewService;
    }

    @Transactional
    public Report submitReport(
            ReportTargetType targetType,
            UUID targetId,
            ReportCategory category,
            String explanation
    ) {
        validateInput(targetType, targetId, category, explanation);

        AuthenticatedUserSummary reporter = currentUserPort.requireCurrentUser();

        if (!reportTargetValidator.exists(targetType, targetId)) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "REPORT_TARGET_NOT_FOUND",
                    "The reported target does not exist or cannot currently be verified."
            );
        }

        Report report = new Report(
                reporter.id(),
                targetType,
                targetId,
                category,
                explanation
        );

        return reportRepository.save(report);
    }

    @Transactional(readOnly = true)
    public List<Report> getMyReports() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();

        return reportRepository.findAllByReporterIdOrderByCreatedAtDesc(user.id());
    }

    @Transactional(readOnly = true)
    public List<Report> getModerationQueue(ReportStatus status) {
        requireModerator();

        if (status == null) {
            return reportRepository.findAllByStatusOrderByCreatedAtAsc(
                    ReportStatus.PENDING
            );
        }

        return reportRepository.findAllByStatusOrderByCreatedAtAsc(status);
    }

    @Transactional(readOnly = true)
    public Report getReportForModeration(UUID reportId) {
        requireModerator();
        return findReport(reportId);
    }

    @Transactional
    public Report markUnderReview(UUID reportId, String reason) {
        return changeStatus(
                reportId,
                reason,
                ReportStatus.PENDING,
                ReportStatus.UNDER_REVIEW,
                Report::markUnderReview,
                "REPORT_MARKED_UNDER_REVIEW"
        );
    }

    @Transactional
    public Report resolveReport(
            UUID reportId,
            ModerationAction action,
            String reason
    ) {
        AuthenticatedUserSummary moderator = requireModerator();
        validateModerationReason(reason);

        if (action == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_MODERATION_ACTION",
                    "A moderation action is required."
            );
        }

        Report report = findReportForUpdate(reportId);
        requireUnderReview(report);

        switch (action) {
            case RESTRICT_ARTWORK -> {
                requireTargetType(report, ReportTargetType.ARTWORK, "Restrict artwork");
                artworkModerationPort.restrictArtwork(report.getTargetId(), report.getId());

                recordEnforcement(moderator.id(), action, report, reason);
            }

            case HIDE_MESSAGE -> {
                requireTargetType(report, ReportTargetType.MESSAGE, "Hide message");
                messageModerationPort.hideMessage(report.getTargetId(), report.getId());

                recordEnforcement(moderator.id(), action, report, reason);
            }

            case HIDE_REVIEW -> {
                requireTargetType(report, ReportTargetType.REVIEW, "Hide review");
                transactionReviewService.hide(report.getTargetId(), moderator.id(), reason);
                recordEnforcement(moderator.id(), action, report, reason);
            }

            case SUSPEND_ACCOUNT -> {
                requireTargetType(report, ReportTargetType.PROFILE, "Suspend account");
                accountModerationPort.suspendAccount(report.getTargetId(), report.getId());

                recordEnforcement(moderator.id(), action, report, reason);
            }

            case CANCEL_AUCTION -> {
                requireTargetType(report, ReportTargetType.AUCTION, "Cancel auction");
                auctionModerationPort.cancelAuction(report.getTargetId(), report.getId());

                recordEnforcement(moderator.id(), action, report, reason);
            }

            case NO_ACTION -> {
                // The report decision itself records this outcome.
            }
        }

        try {
            report.resolve(moderator.id(), action, reason);
        } catch (IllegalStateException exception) {
            throw invalidTransition();
        }

        auditTrailPort.record(
                moderator.id(),
                "REPORT_RESOLVED",
                "REPORT",
                report.getId().toString(),
                ReportStatus.UNDER_REVIEW.name(),
                ReportStatus.RESOLVED.name(),
                reason.trim()
        );

        return reportRepository.save(report);
    }

    @Transactional
    public Report dismissReport(UUID reportId, String reason) {
        AuthenticatedUserSummary moderator = requireModerator();
        validateModerationReason(reason);

        Report report = findReportForUpdate(reportId);
        requireUnderReview(report);

        try {
            report.dismiss(moderator.id(), reason);
        } catch (IllegalStateException exception) {
            throw invalidTransition();
        }

        auditTrailPort.record(
                moderator.id(),
                "REPORT_DISMISSED",
                "REPORT",
                report.getId().toString(),
                ReportStatus.UNDER_REVIEW.name(),
                ReportStatus.DISMISSED.name(),
                reason.trim()
        );

        return reportRepository.save(report);
    }

    private void requireUnderReview(Report report) {
        if (report.getStatus() != ReportStatus.UNDER_REVIEW) {
            throw invalidTransition();
        }
    }

    private DomainException invalidTransition() {
        return new DomainException(
                HttpStatus.CONFLICT,
                "INVALID_REPORT_STATUS_TRANSITION",
                "The report is not in the status required for this action."
        );
    }

    private Report changeStatus(
            UUID reportId,
            String reason,
            ReportStatus expectedStatus,
            ReportStatus newStatus,
            java.util.function.Consumer<Report> transition,
            String action
    ) {
        AuthenticatedUserSummary moderator = requireModerator();
        validateModerationReason(reason);

        Report report = findReportForUpdate(reportId);

        if (report.getStatus() != expectedStatus) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVALID_REPORT_STATUS_TRANSITION",
                    "The report is not in the status required for this action."
            );
        }

        try {
            transition.accept(report);
        } catch (IllegalStateException exception) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INVALID_REPORT_STATUS_TRANSITION",
                    "The requested report status transition is not allowed."
            );
        }

        auditTrailPort.record(
                moderator.id(),
                action,
                "REPORT",
                report.getId().toString(),
                expectedStatus.name(),
                newStatus.name(),
                reason.trim()
        );

        return reportRepository.save(report);
    }

    private void requireTargetType(
            Report report,
            ReportTargetType expectedType,
            String actionName
    ) {
        if (report.getTargetType() != expectedType) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "MODERATION_ACTION_TARGET_MISMATCH",
                    actionName + " can only be applied to "
                            + expectedType.name().toLowerCase(Locale.ROOT)
                            + " reports."
            );
        }
    }

    private void recordEnforcement(
            UUID moderatorId,
            ModerationAction action,
            Report report,
            String reason
    ) {
        enforcementRepository.save(new ModerationEnforcement(
                report.getId(),
                moderatorId,
                action,
                report.getTargetType(),
                report.getTargetId(),
                reason
        ));

        String auditAction = switch (action) {
            case RESTRICT_ARTWORK -> "ARTWORK_RESTRICTED";
            case HIDE_MESSAGE -> "MESSAGE_HIDDEN";
            case HIDE_REVIEW -> "REVIEW_HIDDEN";
            case SUSPEND_ACCOUNT -> "ACCOUNT_SUSPENDED";
            case CANCEL_AUCTION -> "AUCTION_CANCELLED";
            case NO_ACTION -> throw new IllegalArgumentException(
                    "NO_ACTION cannot create an enforcement record."
            );
        };

        auditTrailPort.record(
                moderatorId,
                auditAction,
                report.getTargetType().name(),
                report.getTargetId().toString(),
                null,
                null,
                reason.trim()
        );
    }

    private Report findReportForUpdate(UUID reportId) {
        if (reportId == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REPORT_ID",
                    "A valid report ID is required."
            );
        }

        return reportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "REPORT_NOT_FOUND",
                        "The requested report was not found."
                ));
}

    @Transactional(readOnly = true)
    public Message getMessageEvidenceForModeration(UUID reportId) {
        requireModerator();

        Report report = findReport(reportId);

        if (report.getTargetType() != ReportTargetType.MESSAGE) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "REPORT_TARGET_IS_NOT_MESSAGE",
                    "The requested report does not target a message."
            );
        }

        return messageRepository.findById(report.getTargetId())
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "REPORTED_MESSAGE_NOT_FOUND",
                        "The reported message could not be found."
                ));
    }

    private Report findReport(UUID reportId) {
        if (reportId == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REPORT_ID",
                    "A valid report ID is required."
            );
        }

        return reportRepository.findById(reportId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "REPORT_NOT_FOUND",
                        "The requested report was not found."
                ));
    }

    private AuthenticatedUserSummary requireModerator() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();

        if (!user.hasRole("ADMIN")) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "REPORT_MODERATION_FORBIDDEN",
                    "You are not authorized to moderate reports."
            );
        }

        return user;
    }

    private void validateModerationReason(String reason) {
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_MODERATION_REASON",
                    "A moderation reason between 1 and 1000 characters is required."
            );
        }
    }

    private void validateInput(
            ReportTargetType targetType,
            UUID targetId,
            ReportCategory category,
            String explanation
    ) {
        if (targetType == null || targetId == null || category == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REPORT",
                    "Report target type, target ID, and category are required."
            );
        }

        if (explanation == null || explanation.isBlank()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REPORT_EXPLANATION",
                    "Report explanation cannot be empty."
            );
        }

        if (explanation.trim().length() > MAX_EXPLANATION_LENGTH) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "REPORT_EXPLANATION_TOO_LONG",
                    "Report explanation cannot exceed 2000 characters."
            );
        }
    }
}
