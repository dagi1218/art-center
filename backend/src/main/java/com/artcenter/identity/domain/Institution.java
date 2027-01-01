package com.artcenter.identity.domain;

import com.artcenter.common.exception.DomainException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Institutional gallery, museum, or art space profile (ART-67, FR-GOV-003).
 */
@Entity
@Table(name = "institutions")
public class Institution {

    @Id
    private UUID id;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "institution_type", nullable = false, length = 40)
    private InstitutionType institutionType = InstitutionType.GALLERY;

    @Column(nullable = false, length = 150)
    private String location;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(name = "website_url", length = 500)
    private String websiteUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 32)
    private VerificationStatus verificationStatus = VerificationStatus.UNVERIFIED;

    @Column(name = "created_by_id", nullable = false)
    private UUID createdById;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Institution() {
    }

    public Institution(
            UUID id,
            String name,
            InstitutionType institutionType,
            String location,
            String description,
            String websiteUrl,
            UUID createdById
    ) {
        this.id = id;
        this.name = name;
        this.institutionType = institutionType == null ? InstitutionType.GALLERY : institutionType;
        this.location = location;
        this.description = description;
        this.websiteUrl = websiteUrl;
        this.verificationStatus = VerificationStatus.UNVERIFIED;
        this.createdById = createdById;
    }

    public void updatePermittedFields(
            String name,
            InstitutionType institutionType,
            String location,
            String description,
            String websiteUrl
    ) {
        if (this.verificationStatus == VerificationStatus.REVOKED) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INSTITUTION_REVOKED",
                    "A revoked institutional profile cannot be updated."
            );
        }
        this.name = name;
        if (institutionType != null) {
            this.institutionType = institutionType;
        }
        this.location = location;
        this.description = description;
        this.websiteUrl = websiteUrl;
    }

    public boolean isVerified() {
        return this.verificationStatus == VerificationStatus.VERIFIED;
    }

    public void ensureVerifiedForPrivilegedAction() {
        if (!isVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INSTITUTION_NOT_VERIFIED",
                    "Institutional verification is required before using verified-only privileges."
            );
        }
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

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public InstitutionType getInstitutionType() {
        return institutionType;
    }

    public String getLocation() {
        return location;
    }

    public String getDescription() {
        return description;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public UUID getCreatedById() {
        return createdById;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
