package com.artcenter.trust.api;

import com.artcenter.trust.application.ModerationAppealService;
import com.artcenter.trust.domain.ModerationAppealStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/moderation/appeals", "/api/v1/moderation/appeals"})
public class ModerationAppealController {

    private final ModerationAppealService appealService;

    public ModerationAppealController(ModerationAppealService appealService) {
        this.appealService = appealService;
    }

    @PostMapping("/enforcements/{enforcementId}")
    public ResponseEntity<ModerationAppealResponse> submit(
            @PathVariable UUID enforcementId,
            @Valid @RequestBody SubmitModerationAppealRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(appealService.submit(enforcementId, request.explanation()));
    }

    @GetMapping("/mine")
    public ResponseEntity<List<ModerationAppealResponse>> getMine() {
        return ResponseEntity.ok(appealService.getMyAppeals());
    }

    @GetMapping("/eligible")
    public ResponseEntity<List<AppealableEnforcementResponse>> getEligibleEnforcements() {
        return ResponseEntity.ok(appealService.getAppealableEnforcements());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ModerationAppealResponse>> getQueue(
            @RequestParam(required = false) ModerationAppealStatus status
    ) {
        return ResponseEntity.ok(appealService.getQueue(status));
    }

    @GetMapping("/{appealId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ModerationAppealResponse> getForReview(@PathVariable UUID appealId) {
        return ResponseEntity.ok(appealService.getForReview(appealId));
    }

    @PatchMapping("/{appealId}/decision")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ModerationAppealResponse> decide(
            @PathVariable UUID appealId,
            @Valid @RequestBody DecideModerationAppealRequest request
    ) {
        return ResponseEntity.ok(appealService.decide(appealId, request.outcome(), request.reason()));
    }
}
