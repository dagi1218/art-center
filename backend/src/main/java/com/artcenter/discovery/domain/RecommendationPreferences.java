package com.artcenter.discovery.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "recommendation_preferences")
public class RecommendationPreferences {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "preferred_categories", nullable = false, columnDefinition = "TEXT")
    private List<String> preferredCategories = new ArrayList<>();

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "preferred_mediums", nullable = false, columnDefinition = "TEXT")
    private List<String> preferredMediums = new ArrayList<>();

    protected RecommendationPreferences() {
    }

    public RecommendationPreferences(UUID userId) {
        this.userId = userId;
    }

    public UUID getUserId() {
        return userId;
    }

    public List<String> getPreferredCategories() {
        return List.copyOf(preferredCategories);
    }

    public List<String> getPreferredMediums() {
        return List.copyOf(preferredMediums);
    }

    public void update(List<String> preferredCategories, List<String> preferredMediums) {
        if (preferredCategories != null) {
            this.preferredCategories = new ArrayList<>(preferredCategories);
        }
        if (preferredMediums != null) {
            this.preferredMediums = new ArrayList<>(preferredMediums);
        }
    }
}
