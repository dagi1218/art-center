package com.artcenter.identity.domain;

import com.artcenter.identity.infrastructure.JsonStringListConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Artist authorization application entity (ART-25, FR-ART-001).
 */
@Entity
@Table(name = "artist_applications")
public class ArtistApplication {

    @Id
    private UUID id;

    @Column(name = "applicant_id", nullable = false)
    private UUID applicantId;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(length = 120)
    private String location;

    @Column(name = "primary_medium", nullable = false, length = 80)
    private String primaryMedium;

    @Column(name = "website_url", length = 500)
    private String websiteUrl;

    @Convert(converter = JsonStringListConverter.class)
    @Column(name = "portfolio_urls", nullable = false, columnDefinition = "TEXT")
    private List<String> portfolioUrls;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String statement;

    @Column(name = "declarations_confirmed", nullable = false)
    private boolean declarationsConfirmed;

    @Column(name = "invitation_token", length = 128)
    private String invitationToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ApplicationStatus status = ApplicationStatus.PENDING;

    @Column(name = "reviewer_id")
    private UUID reviewerId;

    @Column(name = "reviewer_note", columnDefinition = "TEXT")
    private String reviewerNote;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ArtistApplication() {
    }

    public ArtistApplication(
            UUID id,
            UUID applicantId,
            String displayName,
            String location,
            String primaryMedium,
            String websiteUrl,
            List<String> portfolioUrls,
            String statement,
            boolean declarationsConfirmed,
            String invitationToken
    ) {
        this.id = id;
        this.applicantId = applicantId;
        this.displayName = displayName;
        this.location = location;
        this.primaryMedium = primaryMedium;
        this.websiteUrl = websiteUrl;
        this.portfolioUrls = portfolioUrls;
        this.statement = statement;
        this.declarationsConfirmed = declarationsConfirmed;
        this.invitationToken = invitationToken;
        this.status = ApplicationStatus.PENDING;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.submittedAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicantId() {
        return applicantId;
    }

    public String getDisplayName() {
        return displayName;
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

    public List<String> getPortfolioUrls() {
        return portfolioUrls;
    }

    public String getStatement() {
        return statement;
    }

    public boolean isDeclarationsConfirmed() {
        return declarationsConfirmed;
    }

    public String getInvitationToken() {
        return invitationToken;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public UUID getReviewerId() {
        return reviewerId;
    }

    public String getReviewerNote() {
        return reviewerNote;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void updatePendingDetails(
            String displayName,
            String location,
            String primaryMedium,
            String websiteUrl,
            List<String> portfolioUrls,
            String statement
    ) {
        if (this.status != ApplicationStatus.PENDING) {
            throw new IllegalStateException("Only PENDING artist applications can be updated in the pending workspace.");
        }
        this.displayName = displayName;
        this.location = location;
        this.primaryMedium = primaryMedium;
        this.websiteUrl = websiteUrl;
        this.portfolioUrls = portfolioUrls == null ? List.of() : List.copyOf(portfolioUrls);
        this.statement = statement;
    }

    public void approve(UUID reviewerId, String note) {
        if (this.status != ApplicationStatus.PENDING) {
            throw new IllegalStateException("Only PENDING artist applications can be approved.");
        }
        this.status = ApplicationStatus.APPROVED;
        this.reviewerId = reviewerId;
        this.reviewerNote = note;
        this.reviewedAt = Instant.now();
    }

    public void reject(UUID reviewerId, String reason) {
        if (this.status != ApplicationStatus.PENDING) {
            throw new IllegalStateException("Only PENDING artist applications can be rejected.");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A rejection reason is required.");
        }
        this.status = ApplicationStatus.REJECTED;
        this.reviewerId = reviewerId;
        this.reviewerNote = reason.trim();
        this.reviewedAt = Instant.now();
    }

    public void resubmit(
            String displayName,
            String location,
            String primaryMedium,
            String websiteUrl,
            List<String> portfolioUrls,
            String statement,
            boolean declarationsConfirmed
    ) {
        if (this.status != ApplicationStatus.REJECTED) {
            throw new IllegalStateException("Only REJECTED artist applications can be resubmitted.");
        }
        this.displayName = displayName;
        this.location = location;
        this.primaryMedium = primaryMedium;
        this.websiteUrl = websiteUrl;
        this.portfolioUrls = portfolioUrls == null ? List.of() : List.copyOf(portfolioUrls);
        this.statement = statement;
        this.declarationsConfirmed = declarationsConfirmed;
        this.status = ApplicationStatus.PENDING;
        this.reviewerId = null;
        this.reviewerNote = null;
        this.reviewedAt = null;
    }
}
