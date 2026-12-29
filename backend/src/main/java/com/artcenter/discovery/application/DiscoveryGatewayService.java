package com.artcenter.discovery.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.discovery.infrastructure.PythonDiscoveryClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Coordinates validated requests to the Python discovery component with graceful fallback
 * so core marketplace browsing and catalog workflows stay available during discovery outages (ART-106).
 */
@Service
public class DiscoveryGatewayService implements DiscoveryIntegrationPort {

    private static final int MAX_CANDIDATES = 500;
    private static final int MAX_RECOMMENDATION_LIMIT = 100;
    private static final int MAX_SIMILARITY_LIMIT = 50;
    private static final int MAX_IMAGE_BYTES = 10 * 1024 * 1024;
    private static final String DEFAULT_ADVISORY_NOTICE =
            "Visual similarity is provided for discovery only and is not proof of "
                    + "authenticity, ownership, copyright, or provenance.";

    private final PythonDiscoveryClient pythonDiscoveryClient;

    public DiscoveryGatewayService(PythonDiscoveryClient pythonDiscoveryClient) {
        this.pythonDiscoveryClient = pythonDiscoveryClient;
    }

    @Override
    public boolean isDiscoveryHealthy() {
        return pythonDiscoveryClient.isHealthy();
    }

    @Override
    public DiscoveryRecommendationResult recommend(DiscoveryRecommendationCommand command) {
        if (command == null || command.userId() == null || command.userId().isBlank()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DISCOVERY_USER",
                    "A valid user identifier is required for personalized discovery recommendations."
            );
        }

        int clampedLimit = Math.min(MAX_RECOMMENDATION_LIMIT, Math.max(1, command.limit()));
        List<DiscoveryCandidateInput> deduplicated = deduplicateCandidates(command.candidates());
        if (deduplicated.isEmpty()) {
            return new DiscoveryRecommendationResult(List.of(), false);
        }

        List<String> normalizedPrefs = command.preferredCategories() == null
                ? List.of()
                : command.preferredCategories().stream()
                        .filter(cat -> cat != null && !cat.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();

        DiscoveryRecommendationCommand sanitizedCommand = new DiscoveryRecommendationCommand(
                command.userId().trim(),
                normalizedPrefs,
                deduplicated,
                clampedLimit
        );

        return pythonDiscoveryClient.fetchRecommendations(sanitizedCommand)
                .map(results -> new DiscoveryRecommendationResult(results, false))
                .orElseGet(() -> new DiscoveryRecommendationResult(
                        fallbackRank(deduplicated, normalizedPrefs, clampedLimit),
                        true
                ));
    }

    @Override
    public DiscoveryRecommendationResult recommendPersonalized(PersonalizedRecommendationCommand command) {
        if (command == null) {
            return new DiscoveryRecommendationResult(List.of(), false);
        }
        int clampedLimit = Math.min(MAX_RECOMMENDATION_LIMIT, Math.max(1, command.limit()));
        List<PersonalizedRecommendationCommand.Candidate> safeCandidates =
                command.candidates() == null ? List.of() : command.candidates().stream()
                        .filter(c -> c != null && c.artworkId() != null && !c.artworkId().isBlank())
                        .limit(MAX_CANDIDATES)
                        .toList();
        if (safeCandidates.isEmpty()) {
            return new DiscoveryRecommendationResult(List.of(), false);
        }

        PersonalizedRecommendationCommand sanitized = new PersonalizedRecommendationCommand(
                safeCandidates,
                command.editorialArtworkIds() == null ? List.of() : command.editorialArtworkIds(),
                command.preferences(),
                command.behaviorSignals() == null ? List.of() : command.behaviorSignals(),
                command.searchSort(),
                clampedLimit
        );

        return pythonDiscoveryClient.fetchPersonalizedRecommendations(sanitized)
                .map(results -> new DiscoveryRecommendationResult(results, false))
                .orElseGet(() -> {
                    List<DiscoveryCandidateInput> fallbackInputs = safeCandidates.stream()
                            .filter(PersonalizedRecommendationCommand.Candidate::isPublic)
                            .map(c -> new DiscoveryCandidateInput(c.artworkId(), c.category()))
                            .toList();
                    List<String> prefs = command.preferences() == null || command.preferences().categories() == null
                            ? List.of()
                            : command.preferences().categories();
                    return new DiscoveryRecommendationResult(
                            fallbackRank(fallbackInputs, prefs, clampedLimit),
                            true
                    );
                });
    }

    @Override
    public DiscoverySimilarityResult searchSimilarByImage(SimilarByImageCommand command) {
        if (command == null) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST, "EMPTY_REFERENCE_IMAGE", "Reference image file must not be empty.");
        }
        validateImage(command.imageBytes(), command.contentType());
        int clampedLimit = Math.min(MAX_SIMILARITY_LIMIT, Math.max(1, command.limit()));
        List<SimilarByImageCommand.Candidate> safeCandidates = command.candidates() == null
                ? List.of()
                : command.candidates().stream()
                        .filter(c -> c != null && c.artworkId() != null && !c.artworkId().isBlank())
                        .limit(MAX_CANDIDATES)
                        .toList();

        SimilarByImageCommand sanitized = new SimilarByImageCommand(
                command.imageBytes(),
                command.filename(),
                command.contentType(),
                safeCandidates,
                clampedLimit
        );

        return pythonDiscoveryClient.fetchSimilarByImage(sanitized)
                .orElseGet(() -> new DiscoverySimilarityResult(DEFAULT_ADVISORY_NOTICE, List.of(), true));
    }

    @Override
    public DiscoveryTrendingResult getTrending(EngagementScoringCommand command) {
        EngagementScoringCommand sanitized = sanitizeEngagementCommand(command);
        if (sanitized.candidates().isEmpty()) {
            return new DiscoveryTrendingResult("ok", List.of(), false);
        }
        return pythonDiscoveryClient.fetchTrending(sanitized)
                .orElseGet(() -> new DiscoveryTrendingResult("unavailable", List.of(), true));
    }

    @Override
    public DiscoveryTrendingResult getPopular(EngagementScoringCommand command) {
        EngagementScoringCommand sanitized = sanitizeEngagementCommand(command);
        if (sanitized.candidates().isEmpty()) {
            return new DiscoveryTrendingResult("ok", List.of(), false);
        }
        return pythonDiscoveryClient.fetchPopular(sanitized)
                .orElseGet(() -> new DiscoveryTrendingResult("unavailable", List.of(), true));
    }

    private EngagementScoringCommand sanitizeEngagementCommand(EngagementScoringCommand command) {
        if (command == null) {
            return new EngagementScoringCommand(List.of(), List.of(), null, 20);
        }
        int clampedLimit = Math.min(MAX_RECOMMENDATION_LIMIT, Math.max(1, command.limit()));
        List<EngagementScoringCommand.Candidate> safeCandidates = command.candidates() == null
                ? List.of()
                : command.candidates().stream()
                        .filter(c -> c != null && c.artworkId() != null && !c.artworkId().isBlank())
                        .limit(MAX_CANDIDATES)
                        .toList();
        List<EngagementScoringCommand.Event> safeEvents = command.events() == null
                ? List.of()
                : command.events().stream()
                        .filter(e -> e != null && e.artworkId() != null && !e.artworkId().isBlank())
                        .toList();
        return new EngagementScoringCommand(safeCandidates, safeEvents, command.asOf(), clampedLimit);
    }

    private void validateImage(byte[] imageBytes, String contentType) {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "EMPTY_REFERENCE_IMAGE",
                    "Reference image file must not be empty."
            );
        }
        if (imageBytes.length > MAX_IMAGE_BYTES) {
            throw new DomainException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "REFERENCE_IMAGE_TOO_LARGE",
                    "Reference image exceeds the 10 MB limit for similarity search."
            );
        }
        if (contentType != null && !contentType.isBlank()
                && !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IMAGE_TYPE",
                    "Similarity search requires an image content type."
            );
        }
    }

    @Override
    public DiscoverySimilarityResult searchSimilar(
            byte[] imageBytes,
            String filename,
            String contentType,
            int limit
    ) {
        validateImage(imageBytes, contentType);
        int clampedLimit = Math.min(MAX_SIMILARITY_LIMIT, Math.max(1, limit));
        return pythonDiscoveryClient.fetchSimilarArtworks(imageBytes, filename, contentType, clampedLimit)
                .orElseGet(() -> new DiscoverySimilarityResult(DEFAULT_ADVISORY_NOTICE, List.of(), true));
    }

    private List<DiscoveryCandidateInput> deduplicateCandidates(List<DiscoveryCandidateInput> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        Map<String, DiscoveryCandidateInput> unique = new LinkedHashMap<>();
        for (DiscoveryCandidateInput item : raw) {
            if (item == null || item.artworkId() == null || item.artworkId().isBlank()) {
                continue;
            }
            String id = item.artworkId().trim();
            String category = (item.category() == null || item.category().isBlank())
                    ? null
                    : item.category().trim();
            unique.putIfAbsent(id, new DiscoveryCandidateInput(id, category));
            if (unique.size() >= MAX_CANDIDATES) {
                break;
            }
        }
        return new ArrayList<>(unique.values());
    }

    private List<ScoredArtworkResult> fallbackRank(
            List<DiscoveryCandidateInput> candidates,
            List<String> preferredCategories,
            int limit
    ) {
        Set<String> prefsLower = preferredCategories.stream()
                .map(c -> c.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        List<DiscoveryCandidateInput> sorted = candidates.stream()
                .sorted((a, b) -> {
                    boolean aMatch = a.category() != null
                            && prefsLower.contains(a.category().toLowerCase(Locale.ROOT));
                    boolean bMatch = b.category() != null
                            && prefsLower.contains(b.category().toLowerCase(Locale.ROOT));
                    return Boolean.compare(bMatch, aMatch);
                })
                .limit(limit)
                .toList();

        int total = Math.max(sorted.size(), 1);
        List<ScoredArtworkResult> fallback = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            double score = Math.round((1.0 - ((double) i / (total + 1))) * 10000.0) / 10000.0;
            fallback.add(new ScoredArtworkResult(sorted.get(i).artworkId(), score));
        }
        return fallback;
    }
}
