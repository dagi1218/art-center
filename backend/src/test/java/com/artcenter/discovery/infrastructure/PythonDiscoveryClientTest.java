package com.artcenter.discovery.infrastructure;

import com.artcenter.discovery.application.DiscoveryCandidateInput;
import com.artcenter.discovery.application.DiscoveryRecommendationCommand;
import com.artcenter.discovery.application.DiscoverySimilarityResult;
import com.artcenter.discovery.application.DiscoveryTrendingResult;
import com.artcenter.discovery.application.EngagementScoringCommand;
import com.artcenter.discovery.application.PersonalizedRecommendationCommand;
import com.artcenter.discovery.application.ScoredArtworkResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PythonDiscoveryClientTest {

    private MockRestServiceServer server;
    private PythonDiscoveryClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8001")
                .defaultHeader("X-Internal-Token", "test-internal-token");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new PythonDiscoveryClient(
                builder.build(),
                new ObjectMapper().registerModule(new JavaTimeModule())
        );
    }

    @Test
    void fetchRecommendationsSendsInternalTokenAndParsesValidResponse() {
        server.expect(requestTo("http://localhost:8001/v1/recommendations"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Token", "test-internal-token"))
                .andExpect(jsonPath("$.userId").value("user-1"))
                .andExpect(jsonPath("$.preferredCategories[0]").value("Sculpture"))
                .andExpect(jsonPath("$.candidateMetadata[0].artworkId").value("aw-1"))
                .andRespond(withSuccess(
                        """
                        {
                          "results": [
                            {"artworkId": "aw-2", "score": 0.95},
                            {"artworkId": "aw-1", "score": 0.70}
                          ]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        Optional<List<ScoredArtworkResult>> result = client.fetchRecommendations(
                new DiscoveryRecommendationCommand(
                        "user-1",
                        List.of("Sculpture"),
                        List.of(
                                new DiscoveryCandidateInput("aw-1", "Painting"),
                                new DiscoveryCandidateInput("aw-2", "Sculpture")
                        ),
                        10
                )
        );

        server.verify();
        assertThat(result).isPresent();
        assertThat(result.get()).extracting(ScoredArtworkResult::artworkId)
                .containsExactly("aw-2", "aw-1");
    }

    @Test
    void fetchRecommendationsReturnsEmptyWhenDiscoveryServiceErrors() {
        server.expect(requestTo("http://localhost:8001/v1/recommendations"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        Optional<List<ScoredArtworkResult>> result = client.fetchRecommendations(
                new DiscoveryRecommendationCommand(
                        "user-1",
                        List.of(),
                        List.of(new DiscoveryCandidateInput("aw-1", "Painting")),
                        5
                )
        );

        server.verify();
        assertThat(result).isEmpty();
    }

    @Test
    void fetchSimilarArtworksSendsMultipartImageWithTokenAndLimit() {
        server.expect(requestTo(containsString("http://localhost:8001/v1/similarity/search?limit=6")))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Token", "test-internal-token"))
                .andRespond(withSuccess(
                        """
                        {
                          "advisoryNotice": "Visual similarity is advisory only.",
                          "results": [
                            {"artworkId": "aw-9", "score": 0.88}
                          ]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        Optional<DiscoverySimilarityResult> response = client.fetchSimilarArtworks(
                new byte[]{1, 2, 3, 4},
                "sketch.png",
                "image/png",
                6
        );

        server.verify();
        assertThat(response).isPresent();
        assertThat(response.get().degraded()).isFalse();
        assertThat(response.get().advisoryNotice()).isEqualTo("Visual similarity is advisory only.");
        assertThat(response.get().results()).hasSize(1);
        assertThat(response.get().results().get(0).artworkId()).isEqualTo("aw-9");
    }

    @Test
    void fetchPersonalizedRecommendationsPostsToPersonalizedEndpoint() {
        server.expect(requestTo("http://localhost:8001/v1/recommendations/personalized"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Token", "test-internal-token"))
                .andExpect(jsonPath("$.candidates[0].artworkId").value("aw-1"))
                .andRespond(withSuccess(
                        """
                        {"results": [{"artworkId": "aw-1", "score": 0.92}]}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        Optional<List<ScoredArtworkResult>> result = client.fetchPersonalizedRecommendations(
                new PersonalizedRecommendationCommand(
                        List.of(new PersonalizedRecommendationCommand.Candidate(
                                "aw-1", true, "Painting", "Oil", List.of("portrait"), 1)),
                        List.of("aw-1"),
                        new PersonalizedRecommendationCommand.Preferences(List.of("Painting"), List.of(), List.of()),
                        List.of(),
                        null,
                        10
                )
        );

        server.verify();
        assertThat(result).isPresent();
        assertThat(result.get().get(0).artworkId()).isEqualTo("aw-1");
    }

    @Test
    void fetchTrendingReturnsStatusAndScores() {
        server.expect(requestTo("http://localhost:8001/v1/discovery/trending"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Token", "test-internal-token"))
                .andRespond(withSuccess(
                        """
                        {"status": "ok", "results": [{"artworkId": "aw-5", "score": 3.5}]}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        Optional<DiscoveryTrendingResult> result = client.fetchTrending(
                new EngagementScoringCommand(
                        List.of(new EngagementScoringCommand.Candidate("aw-5", true, true, true)),
                        List.of(),
                        null,
                        10
                )
        );

        server.verify();
        assertThat(result).isPresent();
        assertThat(result.get().status()).isEqualTo("ok");
        assertThat(result.get().degraded()).isFalse();
        assertThat(result.get().results().get(0).artworkId()).isEqualTo("aw-5");
    }
}
