package com.artcenter.exhibition.api;

import com.artcenter.exhibition.application.ExhibitionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exhibitions")
public class ExhibitionController {
    private final ExhibitionService service;

    public ExhibitionController(ExhibitionService service) { this.service = service; }

    @PostMapping("/proposals")
    @ResponseStatus(HttpStatus.CREATED)
    public ExhibitionProposalResponse propose(@Valid @RequestBody ExhibitionProposalRequest request) {
        return service.propose(request);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExhibitionResponse create(@Valid @RequestBody ExhibitionRequest request) {
        return service.create(request);
    }

    @GetMapping("/{exhibitionId}")
    public ExhibitionResponse get(@PathVariable UUID exhibitionId) { return service.get(exhibitionId); }

    @PostMapping("/{exhibitionId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public void invite(@PathVariable UUID exhibitionId, @Valid @RequestBody ExhibitionInvitationRequest request) {
        service.invite(exhibitionId, request.artistId());
    }

    @PostMapping("/{exhibitionId}/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    public void submit(@PathVariable UUID exhibitionId, @Valid @RequestBody ExhibitionSubmissionRequest request) {
        service.submit(exhibitionId, request);
    }

    @PostMapping("/{exhibitionId}/submissions/{submissionId}/decision")
    public void decide(@PathVariable UUID exhibitionId, @PathVariable UUID submissionId,
                       @Valid @RequestBody ExhibitionDecisionRequest request) {
        service.decide(exhibitionId, submissionId, request);
    }
}
