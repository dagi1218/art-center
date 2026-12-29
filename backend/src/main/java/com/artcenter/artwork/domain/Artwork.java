package com.artcenter.artwork.domain;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Canonical artwork domain entity supporting private pending-artist drafts (ART-27)
 * and upcoming studio/catalog workflows (ART-3).
 */
@Entity
@Table(name = "artworks")
public class Artwork {

    @Id
    private UUID id;

    @Column(name = "artist_id", nullable = false)
    private UUID artistId;

    @Column(name = "artist_name", nullable = false, length = 120)
    private String artistName;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 80)
    private String medium;

    @Column(nullable = false, length = 80)
    private String dimensions;

    @Column(name = "year_created", nullable = false)
    private int yearCreated;

    @Column(name = "price_etb", nullable = false, precision = 14, scale = 2)
    private BigDecimal priceEtb;

    @Column(length = 80)
    private String category;

    @Column(length = 2500)
    private String description;

    @Column(name = "image_url", nullable = false, length = 500)
    private String imageUrl;

    @Column(name = "ownership_details", length = 2500)
    private String ownershipDetails;

    @Column(name = "provenance_details", length = 2500)
    private String provenanceDetails;
    @Column(name = "commercial_status", nullable = false, length = 32)
    private String commercialStatus = "Available";

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_state", nullable = false, length = 32)
    private LifecycleState lifecycleState = LifecycleState.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Visibility visibility = Visibility.PRIVATE;

    @Column(name = "moderation_restricted", nullable = false)
    private boolean moderationRestricted = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_visibility_before_restriction", length = 32)
    private Visibility moderationVisibilityBeforeRestriction;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility_before_archive", length = 32)
    private Visibility visibilityBeforeArchive;

    @Column(name = "administratively_restricted", nullable = false)
    private boolean administrativelyRestricted;

    @Column(name = "administrative_restriction_reason", length = 1000)
    private String administrativeRestrictionReason;

    @Column(name = "authenticity_confirmed", nullable = false)
    private boolean authenticityConfirmed;


    @Column(name = "creation_date")
    private LocalDate creationDate;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "artwork_tags", joinColumns = @JoinColumn(name = "artwork_id"))
    @Column(name = "tag", nullable = false, length = 40)
    private Set<String> tags = new LinkedHashSet<>();

    @Column(name = "authenticity_declaration", length = 2500)
    private String authenticityDeclaration;

    @Column(name = "authenticity_evidence_url", length = 500)
    private String authenticityEvidenceUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "auction_participation_status", nullable = false, length = 32)
    private AuctionParticipationStatus auctionParticipationStatus = AuctionParticipationStatus.NOT_SUBMITTED;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Artwork() {
    }

    private Artwork(
            UUID id,
            UUID artistId,
            String artistName,
            String title,
            String medium,
            String dimensions,
            int yearCreated,
            BigDecimal priceEtb,
            String category,
            String description,
            String imageUrl,
            LifecycleState lifecycleState,
            Visibility visibility,
            boolean authenticityConfirmed
    ) {
        this.id = id;
        this.artistId = artistId;
        this.artistName = artistName;
        this.title = title;
        this.medium = medium;
        this.dimensions = dimensions;
        this.yearCreated = yearCreated;
        this.priceEtb = priceEtb;
        this.category = category;
        this.description = description;
        this.imageUrl = imageUrl;
        this.commercialStatus = "Available";
        this.lifecycleState = lifecycleState;
        this.visibility = visibility;
        this.authenticityConfirmed = authenticityConfirmed;
    }

    /**
     * Creates a private staged draft locked to DRAFT + PRIVATE so pending applicants cannot publish.
     */
    public static Artwork createPrivateDraft(
            UUID id,
            UUID artistId,
            String artistName,
            String title,
            String medium,
            String dimensions,
            int yearCreated,
            BigDecimal priceEtb,
            String category,
            String description,
            String imageUrl,
            boolean authenticityConfirmed
    ) {
        return new Artwork(
                id,
                artistId,
                artistName,
                title,
                medium,
                dimensions,
                yearCreated,
                priceEtb,
                category,
                description,
                imageUrl,
                LifecycleState.DRAFT,
                Visibility.PRIVATE,
                authenticityConfirmed
        );
    }

    public static Artwork createDraft(
        UUID id,
        UUID artistId,
        String artistName,
        String title,
        String medium,
        String dimensions,
        int yearCreated,
        LocalDate creationDate,
        BigDecimal priceEtb,
        String category,
        String description,
        String imageUrl,
        boolean authenticityConfirmed,
        Set<String> tags
    ) {
        Artwork artwork = new Artwork(
            id, artistId, artistName, title, medium, dimensions,
            yearCreated, priceEtb, category, description, imageUrl,
            LifecycleState.DRAFT, Visibility.PRIVATE, authenticityConfirmed
        );
        artwork.creationDate = creationDate;
        artwork.tags.addAll(tags);
        return artwork;
}

    public void updatePrivateDraft(
            String artistName,
            String title,
            String medium,
            String dimensions,
            int yearCreated,
            BigDecimal priceEtb,
            String category,
            String description,
            String imageUrl,
            boolean authenticityConfirmed
    ) {
        ensurePrivateDraftInvariant();
        this.artistName = artistName;
        this.title = title;
        this.medium = medium;
        this.dimensions = dimensions;
        this.yearCreated = yearCreated;
        this.priceEtb = priceEtb;
        this.category = category;
        this.description = description;
        this.imageUrl = imageUrl;
        this.authenticityConfirmed = authenticityConfirmed;
    }

    public void ensurePrivateDraftInvariant() {
        if (moderationRestricted) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ARTWORK_MODERATION_RESTRICTED",
                    "This artwork is restricted by moderation."
            );
        }

        if (this.lifecycleState != LifecycleState.DRAFT
                || this.visibility != Visibility.PRIVATE) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "DRAFT_PUBLICATION_LOCKED",
                    "Only private DRAFT artworks can be modified inside the pending artist workspace."
            );
        }
    }

    public void reserveForBuyNow() {
        if (!"Available".equals(this.commercialStatus)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "ARTWORK_NOT_AVAILABLE",
                    "This artwork is no longer available."
            );
        }

        this.commercialStatus = "Reserved";
    }

    public void updateMetadata(String title, String description, Set<String> tags, String medium,
                               String dimensions, LocalDate creationDate) {
        this.title = title;
        this.description = description;
        this.tags.clear();
        this.tags.addAll(tags);
        this.medium = medium;
        this.dimensions = dimensions;
        this.creationDate = creationDate;
        if (creationDate != null) this.yearCreated = creationDate.getYear();
    }

    public void publish(Visibility requestedVisibility) {
        if (lifecycleState == LifecycleState.ARCHIVED) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_ARCHIVED", "Restore the artwork before publishing it.");
        }
        if (requestedVisibility == null || requestedVisibility == Visibility.PRIVATE) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_PUBLICATION_VISIBILITY",
                    "Published artwork visibility must be PUBLIC or UNLISTED.");
        }
        lifecycleState = LifecycleState.PUBLISHED;
        visibility = requestedVisibility;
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

    public UUID getArtistId() {
        return artistId;
    }

    public String getArtistName() {
        return artistName;
    }

    public String getTitle() {
        return title;
    }

    public String getMedium() {
        return medium;
    }

    public String getDimensions() {
        return dimensions;
    }

    public int getYearCreated() {
        return yearCreated;
    }

    public BigDecimal getPriceEtb() {
        return priceEtb;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getCommercialStatus() {
        return commercialStatus;
    }

    public void reserveForSale() {
        this.commercialStatus = "Reserved";
    }

    public void releaseSaleReservation() {
        this.commercialStatus = "Available";
    }

    public void markSold() {
        this.commercialStatus = "Sold";
    }

    public LifecycleState getLifecycleState() {
        return lifecycleState;
    }

    public Visibility getVisibility() {
        return visibility;
    }
    public void archive() {
        if (lifecycleState == LifecycleState.ARCHIVED) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_ALREADY_ARCHIVED", "Artwork is already archived.");
        }
        visibilityBeforeArchive = visibility;
        lifecycleState = LifecycleState.ARCHIVED;
    }

    public void restore() {
        if (lifecycleState != LifecycleState.ARCHIVED) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_NOT_ARCHIVED", "Only archived artwork can be restored.");
        }
        lifecycleState = visibilityBeforeArchive == Visibility.PRIVATE ? LifecycleState.DRAFT : LifecycleState.PUBLISHED;
        visibility = visibilityBeforeArchive == null ? Visibility.PRIVATE : visibilityBeforeArchive;
        visibilityBeforeArchive = null;
    }

    public void setAdministrativeRestriction(boolean restricted, String reason) {
        if (restricted && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A reason is required when restricting artwork.");
        }
        administrativelyRestricted = restricted;
        administrativeRestrictionReason = restricted ? reason.trim() : null;
    }

    public Visibility getVisibilityBeforeArchive() { return visibilityBeforeArchive; }
    public boolean isAdministrativelyRestricted() { return administrativelyRestricted; }
    public String getAdministrativeRestrictionReason() { return administrativeRestrictionReason; }

    public boolean isModerationRestricted() {
        return moderationRestricted;
    }

    public boolean isAuthenticityConfirmed() {
        return authenticityConfirmed;
    }
    public void updateAuthenticityDeclaration(String declaration, String evidenceUrl) {
        if (lifecycleState == LifecycleState.ARCHIVED) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_ARCHIVED", "Restore the artwork before editing its declaration.");
        }
        if (declaration == null || declaration.isBlank()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "AUTHENTICITY_DECLARATION_REQUIRED", "An artist declaration is required.");
        }
        authenticityDeclaration = declaration.trim();
        authenticityEvidenceUrl = evidenceUrl == null || evidenceUrl.isBlank() ? null : evidenceUrl.trim();
    }

    public void transitionSaleAvailability(SaleAvailabilityStatus next) {
        SaleAvailabilityStatus current;
        try {
            current = SaleAvailabilityStatus.fromLabel(commercialStatus);
        } catch (IllegalArgumentException exception) {
            throw new DomainException(HttpStatus.CONFLICT, "INVALID_SALE_AVAILABILITY_TRANSITION",
                    "The current sale availability state cannot be transitioned by this operation.");
        }
        boolean valid = switch (current) {
            case AVAILABLE -> next == SaleAvailabilityStatus.RESERVED;
            // Active reservations are released/completed through the reservation workflow,
            // which updates both the artwork and its durable reservation record.
            case RESERVED -> false;
            case SOLD -> false;
        };
        if (!valid) {
            throw new DomainException(HttpStatus.CONFLICT, "INVALID_SALE_AVAILABILITY_TRANSITION",
                    "The requested sale availability status transition is not allowed.");
        }
        commercialStatus = next.label();
    }

    public void transitionAuctionParticipation(AuctionParticipationStatus next) {
        boolean valid = switch (auctionParticipationStatus) {
                    case NOT_SUBMITTED, CANCELLED -> next == AuctionParticipationStatus.PENDING_REVIEW;
                    case REJECTED -> next == AuctionParticipationStatus.PENDING_REVIEW
                        || next == AuctionParticipationStatus.CANCELLED;
            case PENDING_REVIEW -> next == AuctionParticipationStatus.APPROVED || next == AuctionParticipationStatus.REJECTED || next == AuctionParticipationStatus.CANCELLED;
                case APPROVED -> next == AuctionParticipationStatus.SCHEDULED || next == AuctionParticipationStatus.ACTIVE
                    || next == AuctionParticipationStatus.PAUSED || next == AuctionParticipationStatus.CANCELLED;
                case SCHEDULED -> next == AuctionParticipationStatus.ACTIVE || next == AuctionParticipationStatus.PAUSED
                    || next == AuctionParticipationStatus.CANCELLED;
                case ACTIVE -> next == AuctionParticipationStatus.PAUSED || next == AuctionParticipationStatus.CLOSED
                    || next == AuctionParticipationStatus.CANCELLED;
                case PAUSED -> next == AuctionParticipationStatus.APPROVED || next == AuctionParticipationStatus.SCHEDULED
                    || next == AuctionParticipationStatus.ACTIVE || next == AuctionParticipationStatus.CANCELLED;
            case CLOSED -> false;
        };
        if (!valid) {
            throw new DomainException(HttpStatus.CONFLICT, "INVALID_AUCTION_PARTICIPATION_TRANSITION",
                    "The requested auction participation status transition is not allowed.");
        }
        auctionParticipationStatus = next;
    }

    public void restoreAuctionParticipationAfterModerationAppeal(AuctionParticipationStatus previous) {
        if (auctionParticipationStatus != AuctionParticipationStatus.CANCELLED || previous == null
                || previous == AuctionParticipationStatus.CANCELLED
                || previous == AuctionParticipationStatus.CLOSED) {
            throw new DomainException(HttpStatus.CONFLICT, "AUCTION_APPEAL_RESTORE_CONFLICT",
                    "The artwork auction state cannot be safely restored.");
        }
        auctionParticipationStatus = previous;
    }

    public String getAuthenticityDeclaration() { return authenticityDeclaration; }
    public String getAuthenticityEvidenceUrl() { return authenticityEvidenceUrl; }
    public AuctionParticipationStatus getAuctionParticipationStatus() { return auctionParticipationStatus; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
    public LocalDate getCreationDate() {
        return creationDate;
    }
    public Set<String> getTags() {
        return tags;
    }
        /**
     * Attaches a media reference to this artwork (ART-37). Keeps the current
     * DRAFT/PRIVATE invariant untouched — the artwork must already be a private draft.
     */
    public void applySensitiveChange(SensitiveChangeType type, String value) {
        switch (type) {
            case PRIMARY_IMAGE -> imageUrl = value;
            case OWNERSHIP -> ownershipDetails = value;
            case PROVENANCE -> provenanceDetails = value;
            case AUTHENTICITY -> authenticityConfirmed = Boolean.parseBoolean(value);
        }
    }
    public void assignImageUrl(String imageUrl) {
        ensurePrivateDraftInvariant();
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new IllegalArgumentException("imageUrl must not be blank.");
        }
        this.imageUrl = imageUrl;
    }

    public void restrictForModeration() {
        if (!moderationRestricted) {
            moderationVisibilityBeforeRestriction = visibility;
        }
        this.moderationRestricted = true;
        this.visibility = Visibility.PRIVATE;
    }

    public void restoreAfterModerationAppeal() {
        if (!moderationRestricted || moderationVisibilityBeforeRestriction == null) {
            throw new IllegalStateException("Artwork has no restorable moderation restriction.");
        }
        moderationRestricted = false;
        visibility = moderationVisibilityBeforeRestriction;
        moderationVisibilityBeforeRestriction = null;
    }

    public String getOwnershipDetails() { return ownershipDetails; }
    public String getProvenanceDetails() { return provenanceDetails; }
}
