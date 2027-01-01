package com.artcenter.identity.domain;

import com.artcenter.identity.infrastructure.CommissionRateListConverter;
import com.artcenter.identity.infrastructure.JsonStringListConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Public professional profile and optional commission pricing guidance for an approved artist (ART-116).
 * Intentionally excludes private contact fields (email, phoneNumber).
 */
@Entity
@Table(name = "artist_profiles")
public class ArtistProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(length = 160)
    private String headline;

    @Column(columnDefinition = "TEXT")
    private String bio;

    @Column(length = 120)
    private String location;

    @Column(name = "primary_medium", length = 80)
    private String primaryMedium;

    @Column(name = "website_url", length = 500)
    private String websiteUrl;

    @Convert(converter = JsonStringListConverter.class)
    @Column(name = "social_links", nullable = false, columnDefinition = "TEXT")
    private List<String> socialLinks = new ArrayList<>();

    @Convert(converter = JsonStringListConverter.class)
    @Column(name = "portfolio_urls", nullable = false, columnDefinition = "TEXT")
    private List<String> portfolioUrls = new ArrayList<>();

    @Column(name = "open_for_commissions", nullable = false)
    private boolean openForCommissions;

    @Column(name = "starting_commission_etb", precision = 14, scale = 2)
    private BigDecimal startingCommissionEtb;

    @Column(name = "commission_rates_note", columnDefinition = "TEXT")
    private String commissionRatesNote;

    @Convert(converter = CommissionRateListConverter.class)
    @Column(name = "commission_rates_json", nullable = false, columnDefinition = "TEXT")
    private List<CommissionRateItem> commissionRates = new ArrayList<>();

    @Column(nullable = false, length = 32)
    private String visibility = "PUBLIC";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ArtistProfile() {
    }

    public ArtistProfile(
            UUID userId,
            String displayName,
            String headline,
            String bio,
            String location,
            String primaryMedium,
            String websiteUrl,
            List<String> socialLinks,
            List<String> portfolioUrls
    ) {
        this.userId = userId;
        this.displayName = displayName;
        this.headline = headline;
        this.bio = bio;
        this.location = location;
        this.primaryMedium = primaryMedium;
        this.websiteUrl = websiteUrl;
        this.socialLinks = socialLinks == null ? new ArrayList<>() : new ArrayList<>(socialLinks);
        this.portfolioUrls = portfolioUrls == null ? new ArrayList<>() : new ArrayList<>(portfolioUrls);
        this.openForCommissions = false;
        this.commissionRates = new ArrayList<>();
        this.visibility = "PUBLIC";
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            String displayName,
            String headline,
            String bio,
            String location,
            String primaryMedium,
            String websiteUrl,
            List<String> socialLinks,
            List<String> portfolioUrls,
            String visibility
    ) {
        if (displayName != null) {
            this.displayName = displayName;
        }
        if (headline != null) {
            this.headline = headline.isBlank() ? null : headline;
        }
        if (bio != null) {
            this.bio = bio.isBlank() ? null : bio;
        }
        if (location != null) {
            this.location = location.isBlank() ? null : location;
        }
        if (primaryMedium != null) {
            this.primaryMedium = primaryMedium.isBlank() ? null : primaryMedium;
        }
        if (websiteUrl != null) {
            this.websiteUrl = websiteUrl.isBlank() ? null : websiteUrl;
        }
        if (socialLinks != null) {
            this.socialLinks = new ArrayList<>(socialLinks);
        }
        if (portfolioUrls != null) {
            this.portfolioUrls = new ArrayList<>(portfolioUrls);
        }
        if (visibility != null) {
            this.visibility = visibility;
        }
    }

    public void updateCommissionSettings(
            Boolean openForCommissions,
            BigDecimal startingCommissionEtb,
            boolean clearStartingCommission,
            String commissionRatesNote,
            List<CommissionRateItem> commissionRates
    ) {
        if (openForCommissions != null) {
            this.openForCommissions = openForCommissions;
        }
        if (clearStartingCommission) {
            this.startingCommissionEtb = null;
        } else if (startingCommissionEtb != null) {
            this.startingCommissionEtb = startingCommissionEtb;
        }
        if (commissionRatesNote != null) {
            this.commissionRatesNote = commissionRatesNote.isBlank() ? null : commissionRatesNote;
        }
        if (commissionRates != null) {
            this.commissionRates = new ArrayList<>(commissionRates);
        }
    }

    public void clearCommissionRates() {
        this.openForCommissions = false;
        this.startingCommissionEtb = null;
        this.commissionRatesNote = null;
        this.commissionRates = new ArrayList<>();
    }

    public void anonymize() {
        this.displayName = "Deleted User";
        this.headline = null;
        this.bio = null;
        this.location = null;
        this.websiteUrl = null;
        this.socialLinks = new ArrayList<>();
        this.portfolioUrls = new ArrayList<>();
        this.visibility = "PRIVATE";
        clearCommissionRates();
    }

    public UUID getUserId() {
        return userId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getHeadline() {
        return headline;
    }

    public String getBio() {
        return bio;
    }

    public String getLocation() {
        return location;
    }

    public String getPrimaryMedium() {
        return primaryMedium;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public List<String> getSocialLinks() {
        return socialLinks == null ? List.of() : List.copyOf(socialLinks);
    }

    public List<String> getPortfolioUrls() {
        return portfolioUrls == null ? List.of() : List.copyOf(portfolioUrls);
    }

    public boolean isOpenForCommissions() {
        return openForCommissions;
    }

    public BigDecimal getStartingCommissionEtb() {
        return startingCommissionEtb;
    }

    public String getCommissionRatesNote() {
        return commissionRatesNote;
    }

    public List<CommissionRateItem> getCommissionRates() {
        return commissionRates == null ? List.of() : List.copyOf(commissionRates);
    }

    public String getVisibility() {
        return visibility;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
