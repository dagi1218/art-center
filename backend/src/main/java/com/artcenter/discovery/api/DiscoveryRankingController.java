package com.artcenter.discovery.api;

import com.artcenter.common.exception.DomainException;
import com.artcenter.discovery.application.DiscoveryIntegrationPort;
import com.artcenter.discovery.application.DiscoveryRecommendationResult;
import com.artcenter.discovery.application.DiscoverySimilarityResult;
import com.artcenter.discovery.application.DiscoveryTrendingResult;
import com.artcenter.discovery.application.EngagementScoringCommand;
import com.artcenter.discovery.application.PersonalizedRecommendationCommand;
import com.artcenter.discovery.application.RecommendationPreferencesService;
import com.artcenter.discovery.application.SimilarByImageCommand;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * Exposes FastAPI discovery ranking endpoints through the Spring Boot gateway with graceful fallback.
 */
@RestController
@RequestMapping("/api/v1/discovery")
@Tag(name = "Discovery", description = "Personalized recommendations, visual similarity, trending & popular scoring")
public class DiscoveryRankingController {

    private final DiscoveryIntegrationPort discoveryPort;
    private final RecommendationPreferencesService preferencesService;
    private final ObjectMapper objectMapper;

    public DiscoveryRankingController(
            DiscoveryIntegrationPort discoveryPort,
            RecommendationPreferencesService preferencesService,
            ObjectMapper objectMapper
    ) {
        this.discoveryPort = discoveryPort;
        this.preferencesService = preferencesService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/recommendations/personalized")
    @Operation(summary = "Rank personalized artwork recommendations using saved user preferences (FR-DSC-004)")
    public DiscoveryRecommendationResult recommendPersonalized(
            @RequestBody PersonalizedRecommendationCommand request
    ) {
        PersonalizedRecommendationCommand.Preferences effectivePrefs = request.preferences();
        if (effectivePrefs == null) {
            DiscoveryPreferencesResponse saved = preferencesService.getCurrentPreferences();
            effectivePrefs = new PersonalizedRecommendationCommand.Preferences(
                    saved.preferredCategories(),
                    saved.preferredMediums(),
                    List.of()
            );
        }
        return discoveryPort.recommendPersonalized(new PersonalizedRecommendationCommand(
                request.candidates(),
                request.editorialArtworkIds(),
                effectivePrefs,
                request.behaviorSignals(),
                request.searchSort(),
                request.limit() <= 0 ? 12 : request.limit()
        ));
    }

    @PostMapping(value = "/recommendations/similar-by-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Rank visually similar candidate artworks from a reference image (FR-DSC-006)")
    public DiscoverySimilarityResult similarByImage(
            @RequestPart("file") MultipartFile file,
            @RequestParam("candidates") String candidatesJson,
            @RequestParam(defaultValue = "8") int limit
    ) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REFERENCE_IMAGE",
                    "Could not read uploaded reference image bytes."
            );
        }
        List<SimilarByImageCommand.Candidate> candidates;
        try {
            candidates = objectMapper.readValue(
                    candidatesJson,
                    new TypeReference<List<SimilarByImageCommand.Candidate>>() {
                    }
            );
        } catch (IOException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CANDIDATES_PAYLOAD",
                    "Candidate metadata must be a valid JSON array."
            );
        }
        return discoveryPort.searchSimilarByImage(new SimilarByImageCommand(
                bytes,
                file.getOriginalFilename(),
                file.getContentType(),
                candidates,
                limit
        ));
    }

    @PostMapping("/trending")
    @Operation(summary = "Score trending artworks from recent engagement signals (FR-DSC-007)")
    public DiscoveryTrendingResult trending(@RequestBody EngagementScoringCommand request) {
        return discoveryPort.getTrending(request);
    }

    @PostMapping("/popular")
    @Operation(summary = "Score popular artworks from longer-term engagement signals (FR-DSC-007)")
    public DiscoveryTrendingResult popular(@RequestBody EngagementScoringCommand request) {
        return discoveryPort.getPopular(request);
    }
}
