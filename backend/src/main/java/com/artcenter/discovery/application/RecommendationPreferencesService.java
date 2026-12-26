package com.artcenter.discovery.application;

import com.artcenter.discovery.api.DiscoveryPreferencesPatchRequest;
import com.artcenter.discovery.api.DiscoveryPreferencesResponse;
import com.artcenter.discovery.domain.RecommendationPreferences;
import com.artcenter.discovery.infrastructure.RecommendationPreferencesRepository;
import com.artcenter.identity.application.CurrentUserPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class RecommendationPreferencesService {

    private final CurrentUserPort currentUserPort;
    private final RecommendationPreferencesRepository repository;

    public RecommendationPreferencesService(
            CurrentUserPort currentUserPort,
            RecommendationPreferencesRepository repository
    ) {
        this.currentUserPort = currentUserPort;
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public DiscoveryPreferencesResponse getCurrentPreferences() {
        return repository.findById(currentUserPort.requireCurrentUser().id())
                .map(DiscoveryPreferencesResponse::from)
                .orElseGet(DiscoveryPreferencesResponse::defaults);
    }

    @Transactional
    public DiscoveryPreferencesResponse updateCurrentPreferences(DiscoveryPreferencesPatchRequest request) {
        List<String> categories = normalize(request.preferredCategories());
        List<String> mediums = normalize(request.preferredMediums());
        if (categories == null && mediums == null) {
            return getCurrentPreferences();
        }

        var currentUserId = currentUserPort.requireCurrentUser().id();
        RecommendationPreferences preferences = repository.findById(currentUserId)
                .orElseGet(() -> new RecommendationPreferences(currentUserId));
        preferences.update(categories, mediums);
        return DiscoveryPreferencesResponse.from(repository.save(preferences));
    }

    @Transactional
    public DiscoveryPreferencesResponse resetCurrentPreferences() {
        var currentUserId = currentUserPort.requireCurrentUser().id();
        repository.deleteById(currentUserId);
        return DiscoveryPreferencesResponse.defaults();
    }

    private List<String> normalize(List<String> values) {
        if (values == null) {
            return null;
        }
        return values.stream()
                .map(String::trim)
                .distinct()
                .toList();
    }
}
