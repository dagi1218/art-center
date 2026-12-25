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
 * Independent curator authorization application (ART-65, FR-GOV-001).
 * Submitting an application keeps status PENDING and never grants CURATOR privileges directly.
 */
@Entity
@Table(name = "curator_applications")
public class CuratorApplication {

    @Id
    private UUID id;

    @Column(name = "applicant_id", nullable = false)
    private UUID applicantId;

    @Column(name = "curatorial_bio", nullable = false, columnDefinition = "TEXT")
    private String curatorialBio;

    @Column(name = "affiliated_institution", length = 150)
    private String affiliatedInstitution;

    @Convert(converter = JsonStringListConverter.class)
    @Column(name = "portfolio_urls", nullable = false, columnDefinition = "TEXT")
    private List<String> portfolioUrls = List.of();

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

    protected CuratorApplication() {
    }

    public CuratorApplication(
            UUID id,
            UUID applicantId,
            String curatorialBio,
            String affiliatedInstitution,
            List<String> portfolioUrls,
            String invitationToken
    ) {
        this.id = id;
        this.applicantId = applicantId;
        this.curatorialBio = curatorialBio;
        this.affiliatedInstitution = affiliatedInstitution;
        this.portfolioUrls = portfolioUrls == null ? List.of() : List.copyOf(portfolioUrls);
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

    public String getCuratorialBio() {
        return curatorialBio;
    }

    public String getAffiliatedInstitution() {
        return affiliatedInstitution;
    }

    public List<String> getPortfolioUrls() {
        return portfolioUrls;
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
}
