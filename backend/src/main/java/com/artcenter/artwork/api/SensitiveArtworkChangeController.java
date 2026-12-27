package com.artcenter.artwork.api;

import com.artcenter.artwork.application.SensitiveArtworkChangeService;
import com.artcenter.artwork.domain.SensitiveArtworkChange;
import com.artcenter.artwork.domain.SensitiveChangeStatus;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/artworks")
@Tag(name = "Artworks")
public class SensitiveArtworkChangeController {
    private final SensitiveArtworkChangeService service;
    public SensitiveArtworkChangeController(SensitiveArtworkChangeService service) { this.service = service; }

    @PostMapping("/{artworkId}/sensitive-changes")
    @ResponseStatus(HttpStatus.CREATED)
    public SensitiveArtworkChange request(@PathVariable UUID artworkId,
                                          @Valid @RequestBody SensitiveArtworkChangeRequest request) {
        return service.request(artworkId, request);
    }

    @GetMapping("/sensitive-changes/mine")
    public List<SensitiveArtworkChange> mine() { return service.myRequests(); }

    @GetMapping("/sensitive-changes/review")
    public List<SensitiveArtworkChange> reviewQueue(@RequestParam(required = false) SensitiveChangeStatus status) {
        return service.reviewQueue(status);
    }

    @PostMapping("/sensitive-changes/{changeId}/approve")
    public SensitiveArtworkChange approve(@PathVariable UUID changeId,
                                          @Valid @RequestBody SensitiveArtworkDecisionRequest request) {
        return service.decide(changeId, true, request.note());
    }

    @PostMapping("/sensitive-changes/{changeId}/reject")
    public SensitiveArtworkChange reject(@PathVariable UUID changeId,
                                         @Valid @RequestBody SensitiveArtworkDecisionRequest request) {
        return service.decide(changeId, false, request.note());
    }
}
