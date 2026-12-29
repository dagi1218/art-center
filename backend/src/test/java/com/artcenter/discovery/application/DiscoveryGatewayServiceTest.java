package com.artcenter.discovery.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.discovery.infrastructure.PythonDiscoveryClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DiscoveryGatewayServiceTest {

    @Mock
    private PythonDiscoveryClient pythonDiscoveryClient;

    @InjectMocks
    private DiscoveryGatewayService gatewayService;

    @Test
    void fallsBackGracefullyWhenPythonDiscoveryIsUnavailableDuringRecommendations() {
        when(pythonDiscoveryClient.fetchRecommendations(any())).thenReturn(Optional.empty());

        DiscoveryRecommendationResult result = gatewayService.recommend(
                new DiscoveryRecommendationCommand(
                        "buyer-1",
                        List.of("Sculpture"),
                        List.of(
                                new DiscoveryCandidateInput("aw-1", "Painting"),
                                new DiscoveryCandidateInput("aw-2", "Sculpture"),
                                new DiscoveryCandidateInput("aw-2", "Sculpture")
                        ),
                        5
                )
        );

        assertThat(result.degraded()).isTrue();
        assertThat(result.results()).extracting(ScoredArtworkResult::artworkId)
                .containsExactly("aw-2", "aw-1");
    }

    @Test
    void returnsNonDegradedResultsWhenPythonDiscoveryResponds() {
        when(pythonDiscoveryClient.fetchRecommendations(any()))
                .thenReturn(Optional.of(List.of(new ScoredArtworkResult("aw-1", 0.91))));

        DiscoveryRecommendationResult result = gatewayService.recommend(
                new DiscoveryRecommendationCommand(
                        "buyer-1",
                        List.of(),
                        List.of(new DiscoveryCandidateInput("aw-1", "Painting")),
                        10
                )
        );

        assertThat(result.degraded()).isFalse();
        assertThat(result.results()).hasSize(1);
    }

    @Test
    void similarityOutageFallsBackWithAdvisoryNoticeWithoutBreakingCaller() {
        when(pythonDiscoveryClient.fetchSimilarArtworks(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        DiscoverySimilarityResult result = gatewayService.searchSimilar(
                new byte[]{10, 20, 30},
                "query.jpg",
                "image/jpeg",
                8
        );

        assertThat(result.degraded()).isTrue();
        assertThat(result.results()).isEmpty();
        assertThat(result.advisoryNotice()).contains("discovery only");
    }

    @Test
    void rejectsEmptyImageOrNonImageContentTypeBeforeCallingPython() {
        assertThatThrownBy(() -> gatewayService.searchSimilar(new byte[0], "empty.png", "image/png", 8))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> gatewayService.searchSimilar(new byte[]{1, 2}, "doc.txt", "text/plain", 8))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        verifyNoInteractions(pythonDiscoveryClient);
    }

    @Test
    void personalizedFallsBackToPublicPreferenceOrderWhenUnavailable() {
        when(pythonDiscoveryClient.fetchPersonalizedRecommendations(any())).thenReturn(Optional.empty());

        DiscoveryRecommendationResult result = gatewayService.recommendPersonalized(
                new PersonalizedRecommendationCommand(
                        List.of(
                                new PersonalizedRecommendationCommand.Candidate("hidden", false, "Painting", null, List.of(), null),
                                new PersonalizedRecommendationCommand.Candidate("aw-1", true, "Sculpture", null, List.of(), null),
                                new PersonalizedRecommendationCommand.Candidate("aw-2", true, "Painting", null, List.of(), null)
                        ),
                        List.of(),
                        new PersonalizedRecommendationCommand.Preferences(List.of("Painting"), List.of(), List.of()),
                        List.of(),
                        null,
                        10
                )
        );

        assertThat(result.degraded()).isTrue();
        assertThat(result.results()).extracting(ScoredArtworkResult::artworkId)
                .containsExactly("aw-2", "aw-1");
    }

    @Test
    void trendingAndPopularFallBackSafelyWhenDiscoveryDown() {
        when(pythonDiscoveryClient.fetchTrending(any())).thenReturn(Optional.empty());
        when(pythonDiscoveryClient.fetchPopular(any())).thenReturn(Optional.empty());

        EngagementScoringCommand cmd = new EngagementScoringCommand(
                List.of(new EngagementScoringCommand.Candidate("aw-1", true, true, true)),
                List.of(),
                null,
                10
        );

        DiscoveryTrendingResult trending = gatewayService.getTrending(cmd);
        DiscoveryTrendingResult popular = gatewayService.getPopular(cmd);

        assertThat(trending.degraded()).isTrue();
        assertThat(trending.status()).isEqualTo("unavailable");
        assertThat(popular.degraded()).isTrue();
        assertThat(popular.status()).isEqualTo("unavailable");
    }
}
