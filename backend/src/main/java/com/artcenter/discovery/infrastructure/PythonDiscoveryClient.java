package com.artcenter.discovery.infrastructure;

import com.artcenter.discovery.application.DiscoveryCandidateInput;
import com.artcenter.discovery.application.DiscoveryRecommendationCommand;
import com.artcenter.discovery.application.DiscoverySimilarityResult;
import com.artcenter.discovery.application.DiscoveryTrendingResult;
import com.artcenter.discovery.application.EngagementScoringCommand;
import com.artcenter.discovery.application.PersonalizedRecommendationCommand;
import com.artcenter.discovery.application.ScoredArtworkResult;
import com.artcenter.discovery.application.SimilarByImageCommand;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Non-blocking authenticated HTTP adapter for the separate Python discovery component (ART-106).
 * Timeouts, HTTP errors, and network outages return empty optionals so callers fall back safely.
 */
@Component
public class PythonDiscoveryClient {

    private static final Logger log = LoggerFactory.getLogger(PythonDiscoveryClient.class);
    private static final String DEFAULT_ADVISORY_NOTICE =
            "Visual similarity is provided for discovery only and is not proof of "
                    + "authenticity, ownership, copyright, or provenance.";

    private final RestClient discoveryRestClient;
    private final ObjectMapper objectMapper;

    public PythonDiscoveryClient(RestClient discoveryRestClient, ObjectMapper objectMapper) {
        this.discoveryRestClient = discoveryRestClient;
        this.objectMapper = objectMapper;
    }

    public boolean isHealthy() {
        try {
            discoveryRestClient.get()
                    .uri("/health")
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception ex) {
            log.debug(
                    "Discovery health check failed: exceptionType={}",
                    ex.getClass().getSimpleName()
            );
            return false;
        }
    }

    public Optional<List<ScoredArtworkResult>> fetchRecommendations(DiscoveryRecommendationCommand command) {
        List<DiscoveryCandidateInput> candidates = command.candidates() == null ? List.of() : command.candidates();
        List<String> preferred = command.preferredCategories() == null ? List.of() : command.preferredCategories();

        RemoteRecommendationRequest payload = new RemoteRecommendationRequest(
                command.userId(),
                preferred,
                candidates.stream().map(DiscoveryCandidateInput::artworkId).toList(),
                candidates.stream()
                        .map(item -> new RemoteCandidateMetadata(item.artworkId(), item.category()))
                        .toList(),
                command.limit()
        );

        try {
            RemoteRecommendationResponse response = discoveryRestClient.post()
                    .uri("/v1/recommendations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(RemoteRecommendationResponse.class);

            if (response == null || response.results() == null) {
                log.warn("Discovery recommendations returned malformed null response; falling back.");
                return Optional.empty();
            }

            List<ScoredArtworkResult> sanitized = sanitizeScores(response.results());
            return Optional.of(sanitized);
        } catch (Exception ex) {
            log.warn(
                    "Discovery recommendation call failed; falling back to core ordering: exceptionType={}",
                    ex.getClass().getSimpleName()
            );
            return Optional.empty();
        }
    }

    public Optional<DiscoverySimilarityResult> fetchSimilarArtworks(
            byte[] imageBytes,
            String filename,
            String contentType,
            int limit
    ) {
        String safeFilename = (filename == null || filename.isBlank()) ? "reference.png" : filename.trim();
        MediaType partMediaType = resolveImageMediaType(contentType);

        ByteArrayResource resource = new ByteArrayResource(imageBytes) {
            @Override
            public String getFilename() {
                return safeFilename;
            }
        };

        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(partMediaType);
        HttpEntity<ByteArrayResource> fileEntity = new HttpEntity<>(resource, partHeaders);

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", fileEntity);

        try {
            RemoteSimilarityResponse response = discoveryRestClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/similarity/search")
                            .queryParam("limit", limit)
                            .build())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(RemoteSimilarityResponse.class);

            if (response == null || response.results() == null) {
                log.warn("Discovery similarity search returned malformed null response; falling back.");
                return Optional.empty();
            }

            String notice = (response.advisoryNotice() == null || response.advisoryNotice().isBlank())
                    ? DEFAULT_ADVISORY_NOTICE
                    : response.advisoryNotice();
            return Optional.of(new DiscoverySimilarityResult(
                    notice,
                    sanitizeScores(response.results()),
                    false
            ));
        } catch (Exception ex) {
            log.warn(
                    "Discovery similarity search failed; falling back safely: exceptionType={}",
                    ex.getClass().getSimpleName()
            );
            return Optional.empty();
        }
    }

    public Optional<List<ScoredArtworkResult>> fetchPersonalizedRecommendations(
            PersonalizedRecommendationCommand command
    ) {
        try {
            RemoteRecommendationResponse response = discoveryRestClient.post()
                    .uri("/v1/recommendations/personalized")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(command)
                    .retrieve()
                    .body(RemoteRecommendationResponse.class);

            if (response == null || response.results() == null) {
                log.warn("Discovery personalized recommendations returned null response; falling back.");
                return Optional.empty();
            }
            return Optional.of(sanitizeScores(response.results()));
        } catch (Exception ex) {
            log.warn(
                    "Discovery personalized recommendation call failed; falling back: exceptionType={}",
                    ex.getClass().getSimpleName()
            );
            return Optional.empty();
        }
    }

    public Optional<DiscoverySimilarityResult> fetchSimilarByImage(SimilarByImageCommand command) {
        String safeFilename = (command.filename() == null || command.filename().isBlank())
                ? "reference.png"
                : command.filename().trim();
        MediaType partMediaType = resolveImageMediaType(command.contentType());

        ByteArrayResource resource = new ByteArrayResource(command.imageBytes()) {
            @Override
            public String getFilename() {
                return safeFilename;
            }
        };

        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(partMediaType);
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new HttpEntity<>(resource, partHeaders));

        try {
            String candidatesJson = objectMapper.writeValueAsString(command.candidates());
            body.add("candidates", candidatesJson);

            RemoteSimilarByImageResponse response = discoveryRestClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/recommendations/similar-by-image")
                            .queryParam("limit", command.limit())
                            .build())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(RemoteSimilarByImageResponse.class);

            if (response == null || response.results() == null) {
                log.warn("Discovery similar-by-image returned null response; falling back.");
                return Optional.empty();
            }
            String notice = (response.advisoryNotice() == null || response.advisoryNotice().isBlank())
                    ? DEFAULT_ADVISORY_NOTICE
                    : response.advisoryNotice();
            boolean degraded = "unavailable".equalsIgnoreCase(response.status());
            return Optional.of(new DiscoverySimilarityResult(
                    notice,
                    sanitizeScores(response.results()),
                    degraded
            ));
        } catch (Exception ex) {
            log.warn(
                    "Discovery similar-by-image call failed; falling back safely: exceptionType={}",
                    ex.getClass().getSimpleName()
            );
            return Optional.empty();
        }
    }

    public Optional<DiscoveryTrendingResult> fetchTrending(EngagementScoringCommand command) {
        return fetchEngagementRanking("/v1/discovery/trending", command);
    }

    public Optional<DiscoveryTrendingResult> fetchPopular(EngagementScoringCommand command) {
        return fetchEngagementRanking("/v1/discovery/popular", command);
    }

    private Optional<DiscoveryTrendingResult> fetchEngagementRanking(
            String path,
            EngagementScoringCommand command
    ) {
        try {
            RemoteTrendingResponse response = discoveryRestClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(command)
                    .retrieve()
                    .body(RemoteTrendingResponse.class);

            if (response == null || response.results() == null) {
                log.warn("Discovery engagement endpoint {} returned null response; falling back.", path);
                return Optional.empty();
            }
            String status = (response.status() == null || response.status().isBlank())
                    ? "ok"
                    : response.status();
            boolean degraded = "unavailable".equalsIgnoreCase(status);
            return Optional.of(new DiscoveryTrendingResult(
                    status,
                    sanitizeScores(response.results()),
                    degraded
            ));
        } catch (Exception ex) {
            log.warn(
                    "Discovery engagement endpoint {} failed; falling back: exceptionType={}",
                    path,
                    ex.getClass().getSimpleName()
            );
            return Optional.empty();
        }
    }

    private List<ScoredArtworkResult> sanitizeScores(List<RemoteScoredArtwork> rawItems) {
        return rawItems.stream()
                .filter(Objects::nonNull)
                .filter(item -> item.artworkId() != null && !item.artworkId().isBlank())
                .filter(item -> Double.isFinite(item.score()) && item.score() >= 0.0)
                .map(item -> new ScoredArtworkResult(item.artworkId().trim(), item.score()))
                .toList();
    }

    private MediaType resolveImageMediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return MediaType.IMAGE_PNG;
        }
        try {
            return MediaType.parseMediaType(contentType);
        } catch (IllegalArgumentException ex) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private record RemoteCandidateMetadata(String artworkId, String category) {
    }

    private record RemoteRecommendationRequest(
            String userId,
            List<String> preferredCategories,
            List<String> candidateArtworkIds,
            List<RemoteCandidateMetadata> candidateMetadata,
            int limit
    ) {
    }

    private record RemoteScoredArtwork(String artworkId, double score) {
    }

    private record RemoteRecommendationResponse(List<RemoteScoredArtwork> results) {
    }

    private record RemoteSimilarityResponse(String advisoryNotice, List<RemoteScoredArtwork> results) {
    }

    private record RemoteSimilarByImageResponse(
            String advisoryNotice,
            String status,
            String error,
            String message,
            List<RemoteScoredArtwork> results
    ) {
    }

    private record RemoteTrendingResponse(String status, List<RemoteScoredArtwork> results) {
    }
}
