package com.artcenter.trust.api;

import com.artcenter.trust.application.ReportService;
import com.artcenter.trust.domain.ReportStatus;
import com.artcenter.communication.domain.Message;
import com.artcenter.trust.api.MessageReportEvidenceResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/reports", "/api/v1/reports"})
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<ReportResponse> submitReport(
            @Valid @RequestBody SubmitReportRequest request
    ) {
        var report = reportService.submitReport(
                request.targetType(),
                request.targetId(),
                request.category(),
                request.explanation()
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ReportResponse.from(report));
    }

    @GetMapping("/mine")
    public ResponseEntity<List<ReportResponse>> getMyReports() {
        List<ReportResponse> reports = reportService.getMyReports()
                .stream()
                .map(ReportResponse::from)
                .toList();

        return ResponseEntity.ok(reports);
    }

    @GetMapping("/moderation")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ModeratorReportResponse>> getModerationQueue(
            @RequestParam(required = false) ReportStatus status
    ) {
        List<ModeratorReportResponse> reports = reportService
                .getModerationQueue(status)
                .stream()
                .map(ModeratorReportResponse::from)
                .toList();

        return ResponseEntity.ok(reports);
    }

    @GetMapping("/moderation/{reportId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ModeratorReportResponse> getReportForModeration(
            @PathVariable UUID reportId
    ) {
        return ResponseEntity.ok(
                ModeratorReportResponse.from(
                        reportService.getReportForModeration(reportId)
                )
        );
    }

    @GetMapping("/moderation/{reportId}/evidence/message")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<MessageReportEvidenceResponse> getMessageEvidence(
            @PathVariable UUID reportId
    ) {
        Message message = reportService.getMessageEvidenceForModeration(reportId);

        return ResponseEntity.ok(
                MessageReportEvidenceResponse.from(message)
        );
    }

    @PatchMapping("/moderation/{reportId}/review")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ModeratorReportResponse> markUnderReview(
            @PathVariable UUID reportId,
            @Valid @RequestBody ModerateReportRequest request
    ) {
        return ResponseEntity.ok(
                ModeratorReportResponse.from(
                        reportService.markUnderReview(reportId, request.reason())
                )
        );
    }

    @PatchMapping("/moderation/{reportId}/resolve")
    @PreAuthorize("hasRole('ADMIN')")
        public ResponseEntity<ModeratorReportResponse> resolveReport(
                @PathVariable UUID reportId,
                @Valid @RequestBody ResolveReportRequest request
        ) {
        return ResponseEntity.ok(
                ModeratorReportResponse.from(
                        reportService.resolveReport(
                                reportId,
                                request.action(),
                                request.reason()
                        )
                )
        );
        }

    @PatchMapping("/moderation/{reportId}/dismiss")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ModeratorReportResponse> dismissReport(
            @PathVariable UUID reportId,
            @Valid @RequestBody ModerateReportRequest request
    ) {
        return ResponseEntity.ok(
                ModeratorReportResponse.from(
                        reportService.dismissReport(reportId, request.reason())
                )
        );
    }
}