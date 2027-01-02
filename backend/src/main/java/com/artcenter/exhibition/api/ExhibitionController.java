package com.artcenter.exhibition.api;

import com.artcenter.exhibition.application.ExhibitionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;
import java.util.List;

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

    @GetMapping
    public ExhibitionPageResponse browse(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return service.browse(page, size);
    }

    @GetMapping("/favorites")
    public List<UUID> favorites() { return service.favorites(); }

    @GetMapping("/{exhibitionId}/artworks")
    public List<UUID> participatingArtworks(@PathVariable UUID exhibitionId) {
        return service.participatingArtworkIds(exhibitionId);
    }

    @PutMapping("/{exhibitionId}/favorite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void favorite(@PathVariable UUID exhibitionId) { service.favorite(exhibitionId); }

    @DeleteMapping("/{exhibitionId}/favorite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfavorite(@PathVariable UUID exhibitionId) { service.unfavorite(exhibitionId); }

    @PostMapping("/{exhibitionId}/artworks/{artworkId}/interest")
    @ResponseStatus(HttpStatus.CREATED)
    public void expressPurchaseInterest(@PathVariable UUID exhibitionId, @PathVariable UUID artworkId) {
        service.expressPurchaseInterest(exhibitionId, artworkId);
    }

    @PostMapping("/{exhibitionId}/lifecycle")
    public ExhibitionResponse transition(@PathVariable UUID exhibitionId,
                                         @Valid @RequestBody ExhibitionLifecycleRequest request) {
        return service.transition(exhibitionId, request);
    }

    @PatchMapping("/{exhibitionId}/visibility")
    public ExhibitionResponse setVisibility(@PathVariable UUID exhibitionId,
                                            @Valid @RequestBody ExhibitionVisibilityRequest request) {
        return service.setVisibility(exhibitionId, request.visibility());
    }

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
