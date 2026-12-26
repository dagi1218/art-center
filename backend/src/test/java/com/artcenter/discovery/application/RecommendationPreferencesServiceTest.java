package com.artcenter.discovery.application;

import com.artcenter.discovery.api.DiscoveryPreferencesPatchRequest;
import com.artcenter.discovery.domain.RecommendationPreferences;
import com.artcenter.discovery.infrastructure.RecommendationPreferencesRepository;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationPreferencesServiceTest {

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private RecommendationPreferencesRepository repository;

    @InjectMocks
    private RecommendationPreferencesService service;

    @Test
    void returnsEmptyDefaultsWhenNoPreferencesHaveBeenSaved() {
        UUID userId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(currentUser(userId));
        when(repository.findById(userId)).thenReturn(Optional.empty());

        assertThat(service.getCurrentPreferences().preferredCategories()).isEmpty();
        assertThat(service.getCurrentPreferences().preferredMediums()).isEmpty();
    }

    @Test
    void patchNormalizesUpdatedValuesAndPreservesOmittedValues() {
        UUID userId = UUID.randomUUID();
        RecommendationPreferences existing = new RecommendationPreferences(userId);
        existing.update(List.of("Painting"), List.of("Oil"));
        when(currentUserPort.requireCurrentUser()).thenReturn(currentUser(userId));
        when(repository.findById(userId)).thenReturn(Optional.of(existing));
        when(repository.save(any(RecommendationPreferences.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.updateCurrentPreferences(new DiscoveryPreferencesPatchRequest(
                List.of(" Sculpture ", "Sculpture", "Photography"),
                null
        ));

        assertThat(result.preferredCategories()).containsExactly("Sculpture", "Photography");
        assertThat(result.preferredMediums()).containsExactly("Oil");
        verify(repository).save(existing);
    }

    private AuthenticatedUserSummary currentUser(UUID userId) {
        return new AuthenticatedUserSummary(
                userId,
                "user@example.com",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER")
        );
    }
}
