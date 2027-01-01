package com.artcenter.discovery.infrastructure;

import com.artcenter.discovery.domain.RecommendationPreferences;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RecommendationPreferencesRepository extends JpaRepository<RecommendationPreferences, UUID> {
}
