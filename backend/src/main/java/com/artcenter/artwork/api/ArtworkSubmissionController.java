package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkSubmissionService;
import com.artcenter.artwork.domain.ArtworkReviewStatus;
import com.artcenter.artwork.domain.ArtworkSubmission;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/artworks")
@Tag(name = "Artworks")
public class ArtworkSubmissionController {
    private final ArtworkSubmissionService service;
    public ArtworkSubmissionController(ArtworkSubmissionService service) { this.service = service; }

    @PostMapping("/{artworkId}/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    public ArtworkSubmission submit(@PathVariable UUID artworkId, @Valid @RequestBody CreateArtworkSubmissionRequest request) {
        return service.submit(artworkId, request);
    }

    @GetMapping("/submissions/mine")
    public List<ArtworkSubmission> mySubmissions() { return service.mySubmissions(); }

    @GetMapping("/submissions/review")
    public List<ArtworkSubmission> submissionsForReview(@RequestParam(required = false) ArtworkReviewStatus status) {
        return service.submissionsForReview(status);
    }

    @PostMapping("/submissions/{submissionId}/approve")
    public ArtworkSubmission approve(@PathVariable UUID submissionId, @Valid @RequestBody ArtworkSubmissionDecisionRequest request) {
        return service.decide(submissionId, true, request.note());
    }

    @PostMapping("/submissions/{submissionId}/reject")
    public ArtworkSubmission reject(@PathVariable UUID submissionId, @Valid @RequestBody ArtworkSubmissionDecisionRequest request) {
        return service.decide(submissionId, false, request.note());
    }
}
