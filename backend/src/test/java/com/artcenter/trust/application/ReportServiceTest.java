
package com.artcenter.trust.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.AccountModerationPort;
import com.artcenter.common.ports.ArtworkModerationPort;
import com.artcenter.common.ports.AuctionModerationPort;
import com.artcenter.common.ports.MessageModerationPort;
import com.artcenter.communication.domain.Message;
import com.artcenter.communication.infrastructure.MessageRepository;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.trust.domain.ModerationAction;
import com.artcenter.trust.domain.Report;
import com.artcenter.trust.domain.ReportCategory;
import com.artcenter.trust.domain.ReportStatus;
import com.artcenter.trust.domain.ReportTargetType;
import com.artcenter.trust.infrastructure.ModerationEnforcementRepository;
import com.artcenter.trust.infrastructure.ReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.Assert.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private ReportTargetValidator reportTargetValidator;

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private AuditTrailPort auditTrailPort;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ArtworkModerationPort artworkModerationPort;

    @Mock
    private MessageModerationPort messageModerationPort;

    @Mock
    private AccountModerationPort accountModerationPort;

    @Mock
    private AuctionModerationPort auctionModerationPort;

    @Mock
    private ModerationEnforcementRepository enforcementRepository;

    @Mock
    private TransactionReviewService transactionReviewService;

    @InjectMocks
    private ReportService reportService;

    private UUID reporterId;
    private UUID targetId;

    @BeforeEach
    void setUp() {
        reporterId = UUID.randomUUID();
        targetId = UUID.randomUUID();
    }

    private AuthenticatedUserSummary userWithRole(String role) {
        return new AuthenticatedUserSummary(
                reporterId,
                "user@example.com",
                true,
                true,
                "ACTIVE",
                Set.of(role)
        );
    }

    private Report createReport() {
        return createReport(ReportTargetType.ARTWORK, targetId);
    }

    private Report createReport(
            ReportTargetType targetType,
            UUID targetId
    ) {
        return new Report(
                reporterId,
                targetType,
                targetId,
                ReportCategory.SPAM,
                "This content appears suspicious."
        );
    }

    @Test
    void submitReportShouldSavePendingReportForAuthenticatedUser() {
        when(reportRepository.save(any(Report.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("USER"));
        when(reportTargetValidator.exists(ReportTargetType.ARTWORK, targetId))
                .thenReturn(true);

        Report result = reportService.submitReport(
                ReportTargetType.ARTWORK,
                targetId,
                ReportCategory.SPAM,
                "Suspicious artwork listing."
        );

        assertThat(result.getReporterId()).isEqualTo(reporterId);
        assertThat(result.getStatus()).isEqualTo(ReportStatus.PENDING);
        verify(reportRepository).save(any(Report.class));
    }

    @Test
    void getMyReportsShouldReturnOnlyCurrentUsersReports() {
        Report ownReport = createReport();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("USER"));
        when(reportRepository.findAllByReporterIdOrderByCreatedAtDesc(reporterId))
                .thenReturn(List.of(ownReport));

        List<Report> result = reportService.getMyReports();

        assertThat(result).containsExactly(ownReport);
        verify(reportRepository)
                .findAllByReporterIdOrderByCreatedAtDesc(reporterId);
        verify(reportRepository, never()).findAll();
    }

    @Test
    void nonAdminShouldNotAccessModerationQueue() {
        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("USER"));

        assertThatThrownBy(() -> reportService.getModerationQueue(null))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("not authorized");

        verifyNoInteractions(reportRepository);
    }

    @Test
    void nonAdminShouldNotChangeReportStatus() {
        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("CURATOR"));

        assertThatThrownBy(() ->
                reportService.markUnderReview(UUID.randomUUID(), "Review requested.")
        ).isInstanceOf(DomainException.class);

        verifyNoInteractions(reportRepository, auditTrailPort);
    }

    @Test
    void adminShouldMovePendingReportToReviewAndRecordAudit() {
        Report report = createReport();
        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));
        when(reportRepository.save(any(Report.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Report result = reportService.markUnderReview(
                reportId,
                "Moderator started investigating."
        );

        assertThat(result.getStatus()).isEqualTo(ReportStatus.UNDER_REVIEW);

        verify(reportRepository).save(report);
        verify(auditTrailPort).record(
                reporterId,
                "REPORT_MARKED_UNDER_REVIEW",
                "REPORT",
                reportId.toString(),
                "PENDING",
                "UNDER_REVIEW",
                "Moderator started investigating."
        );
    }

    @Test
    void adminShouldResolveReportAndRecordDecisionAndAudit() {
        Report report = createReport();
        report.markUnderReview();
        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));
        when(reportRepository.save(any(Report.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Report result = reportService.resolveReport(
                reportId,
                ModerationAction.RESTRICT_ARTWORK,
                "Investigation confirmed the reported issue."
        );

        verify(artworkModerationPort).restrictArtwork(targetId, reportId);

        assertThat(result.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(result.getDecisionModeratorId()).isEqualTo(reporterId);
        assertThat(result.getDecisionAction())
                .isEqualTo(ModerationAction.RESTRICT_ARTWORK);
        assertThat(result.getDecisionReason())
                .isEqualTo("Investigation confirmed the reported issue.");
        assertThat(result.getDecidedAt()).isNotNull();

        verify(reportRepository).save(report);
        verify(auditTrailPort).record(
                reporterId,
                "REPORT_RESOLVED",
                "REPORT",
                reportId.toString(),
                "UNDER_REVIEW",
                "RESOLVED",
                "Investigation confirmed the reported issue."
        );
    }

    @Test
    void adminShouldDismissReportAndRecordDecisionAndAudit() {
        Report report = createReport();
        report.markUnderReview();
        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));
        when(reportRepository.save(any(Report.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Report result = reportService.dismissReport(
                reportId,
                "Investigation found insufficient evidence."
        );

        assertThat(result.getStatus()).isEqualTo(ReportStatus.DISMISSED);
        assertThat(result.getDecisionModeratorId()).isEqualTo(reporterId);
        assertThat(result.getDecisionAction()).isEqualTo(ModerationAction.NO_ACTION);
        assertThat(result.getDecisionReason())
                .isEqualTo("Investigation found insufficient evidence.");
        assertThat(result.getDecidedAt()).isNotNull();

        verify(reportRepository).save(report);
        verify(auditTrailPort).record(
                reporterId,
                "REPORT_DISMISSED",
                "REPORT",
                reportId.toString(),
                "UNDER_REVIEW",
                "DISMISSED",
                "Investigation found insufficient evidence."
        );
    }

    @Test
    void adminShouldNotResolvePendingReportDirectly() {
        Report report = createReport();
        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));

        assertThatThrownBy(() ->
                reportService.resolveReport(
                        reportId,
                        ModerationAction.RESTRICT_ARTWORK,
                        "Attempted direct resolution."
                )
        ).isInstanceOf(DomainException.class);

        assertThat(report.getStatus()).isEqualTo(ReportStatus.PENDING);
        assertThat(report.getDecisionAction()).isNull();

        verify(reportRepository, never()).save(any());
        verifyNoInteractions(auditTrailPort, artworkModerationPort);
    }

    @Test
    void adminShouldNotStartReviewTwice() {
        Report report = createReport();
        report.markUnderReview();
        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));

        assertThatThrownBy(() ->
                reportService.markUnderReview(reportId, "Duplicate review attempt.")
        ).isInstanceOf(DomainException.class);

        assertThat(report.getStatus()).isEqualTo(ReportStatus.UNDER_REVIEW);

        verify(reportRepository, never()).save(any());
        verifyNoInteractions(auditTrailPort);
    }

    @Test
    void moderationShouldRejectBlankReason() {
        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));

        assertThatThrownBy(() ->
                reportService.markUnderReview(UUID.randomUUID(), " ")
        ).isInstanceOf(DomainException.class);

        verifyNoInteractions(reportRepository, auditTrailPort);
    }

    @Test
    void adminShouldRetrieveMessageEvidence() {
        Report report = new Report(
                reporterId,
                ReportTargetType.MESSAGE,
                targetId,
                ReportCategory.HARASSMENT,
                "Inappropriate message"
        );

        Message message = mock(Message.class);

        when(currentUserPort.requireCurrentUser())
                .thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findById(report.getId()))
                .thenReturn(Optional.of(report));
        when(messageRepository.findById(targetId))
                .thenReturn(Optional.of(message));

        assertSame(
                message,
                reportService.getMessageEvidenceForModeration(report.getId())
        );

        verify(messageRepository).findById(targetId);
    }

    @Test
    void nonAdminShouldNotRetrieveMessageEvidence() {
        when(currentUserPort.requireCurrentUser())
                .thenReturn(userWithRole("USER"));

        assertThrows(
                DomainException.class,
                () -> reportService.getMessageEvidenceForModeration(UUID.randomUUID())
        );

        verifyNoInteractions(messageRepository);
    }

    @Test
    void shouldRejectMessageEvidenceForNonMessageReport() {
        Report report = createReport();

        when(currentUserPort.requireCurrentUser())
                .thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findById(report.getId()))
                .thenReturn(Optional.of(report));

        assertThrows(
                DomainException.class,
                () -> reportService.getMessageEvidenceForModeration(report.getId())
        );

        verifyNoInteractions(messageRepository);
    }

    @Test
    void shouldRejectMissingReportedMessage() {
        Report report = new Report(
                reporterId,
                ReportTargetType.MESSAGE,
                targetId,
                ReportCategory.HARASSMENT,
                "Inappropriate message"
        );

        when(currentUserPort.requireCurrentUser())
                .thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findById(report.getId()))
                .thenReturn(Optional.of(report));
        when(messageRepository.findById(targetId))
                .thenReturn(Optional.empty());

        assertThrows(
                DomainException.class,
                () -> reportService.getMessageEvidenceForModeration(report.getId())
        );
    }

    // Enforcement tests

    @Test
    void adminShouldRestrictArtworkWhenResolvingArtworkReport() {
        UUID artworkId = UUID.randomUUID();

        Report report = createReport(ReportTargetType.ARTWORK, artworkId);
        report.markUnderReview();

        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));
        when(reportRepository.save(any(Report.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Report resolved = reportService.resolveReport(
                reportId,
                ModerationAction.RESTRICT_ARTWORK,
                "Confirmed policy violation."
        );

        verify(artworkModerationPort).restrictArtwork(artworkId, reportId);

        verify(enforcementRepository).save(argThat(enforcement ->
                enforcement.getReportId().equals(reportId)
                        && enforcement.getModeratorId().equals(userWithRole("ADMIN").id())
                        && enforcement.getAction().equals("RESTRICT_ARTWORK")
                        && enforcement.getTargetId().equals(artworkId)
        ));

        assertThat(resolved.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(resolved.getDecisionAction())
                .isEqualTo(ModerationAction.RESTRICT_ARTWORK);
    }

    @Test
    void adminShouldNotRestrictArtworkForNonArtworkReport() {
        UUID messageId = UUID.randomUUID();

        Report report = createReport(ReportTargetType.MESSAGE, messageId);
        report.markUnderReview();

        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));

        assertThatThrownBy(() -> reportService.resolveReport(
                reportId,
                ModerationAction.RESTRICT_ARTWORK,
                "Confirmed policy violation."
        )).isInstanceOf(DomainException.class);

        verify(artworkModerationPort, never()).restrictArtwork(any(), any());
        verify(enforcementRepository, never()).save(any());
        verify(reportRepository, never()).save(any(Report.class));

        assertThat(report.getStatus()).isEqualTo(ReportStatus.UNDER_REVIEW);
    }

    @Test
    void adminShouldHideReviewWhenResolvingReviewReport() {
        UUID reviewId=UUID.randomUUID();
        Report report=createReport(ReportTargetType.REVIEW,reviewId);
        report.markUnderReview();
        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(report.getId())).thenReturn(Optional.of(report));
        when(reportRepository.save(any(Report.class))).thenAnswer(invocation->invocation.getArgument(0));

        Report resolved=reportService.resolveReport(report.getId(),ModerationAction.HIDE_REVIEW,"Review violates policy.");

        verify(transactionReviewService).hide(reviewId,reporterId,"Review violates policy.");
        verify(enforcementRepository).save(argThat(enforcement->enforcement.getAction().equals("HIDE_REVIEW")
                && enforcement.getTargetType().equals("REVIEW")&&enforcement.getTargetId().equals(reviewId)));
        assertThat(resolved.getStatus()).isEqualTo(ReportStatus.RESOLVED);
    }

    @Test
    void adminShouldResolveWithNoActionWithoutInvokingEnforcement() {
        UUID artworkId = UUID.randomUUID();

        Report report = createReport(ReportTargetType.ARTWORK, artworkId);
        report.markUnderReview();

        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));
        when(reportRepository.save(any(Report.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Report resolved = reportService.resolveReport(
                reportId,
                ModerationAction.NO_ACTION,
                "Investigation found no policy violation."
        );

        verify(artworkModerationPort, never()).restrictArtwork(any(), any());
        verify(enforcementRepository, never()).save(any());

        assertThat(resolved.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(resolved.getDecisionAction())
                .isEqualTo(ModerationAction.NO_ACTION);
    }

    @Test
    void adminShouldNotResolveReportWithMismatchedAction() {
        UUID artworkId = UUID.randomUUID();

        Report report = createReport(ReportTargetType.ARTWORK, artworkId);
        report.markUnderReview();

        UUID reportId = report.getId();

        when(currentUserPort.requireCurrentUser()).thenReturn(userWithRole("ADMIN"));
        when(reportRepository.findByIdForUpdate(reportId)).thenReturn(Optional.of(report));

        assertThatThrownBy(() -> reportService.resolveReport(
                reportId,
                ModerationAction.HIDE_MESSAGE,
                "Confirmed policy violation."
        )).isInstanceOf(DomainException.class);

        verify(messageModerationPort, never()).hideMessage(any(), any());
        verify(enforcementRepository, never()).save(any());
        verify(reportRepository, never()).save(any(Report.class));

        assertThat(report.getStatus()).isEqualTo(ReportStatus.UNDER_REVIEW);
    }


}
