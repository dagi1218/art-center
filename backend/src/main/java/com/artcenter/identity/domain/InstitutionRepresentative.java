package com.artcenter.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Links an authorized representative account to an institution (ART-67, ART-69).
 */
@Entity
@Table(name = "institution_representatives")
public class InstitutionRepresentative {

    @Id
    private UUID id;

    @Column(name = "institution_id", nullable = false)
    private UUID institutionId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "permission_scope", nullable = false, length = 32)
    private RepresentativeScope permissionScope = RepresentativeScope.MANAGER;

    @Column(nullable = false, length = 32)
    private String status = "ACTIVE";

    @Column(name = "assigned_by_id")
    private UUID assignedById;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    protected InstitutionRepresentative() {
    }

    public InstitutionRepresentative(
            UUID id,
            UUID institutionId,
            UUID userId,
            RepresentativeScope permissionScope,
            UUID assignedById
    ) {
        this.id = id;
        this.institutionId = institutionId;
        this.userId = userId;
        this.permissionScope = permissionScope == null ? RepresentativeScope.MANAGER : permissionScope;
        this.status = "ACTIVE";
        this.assignedById = assignedById;
    }

    public boolean canEditProfile() {
        return "ACTIVE".equalsIgnoreCase(status)
                && (permissionScope == RepresentativeScope.MANAGER
                || permissionScope == RepresentativeScope.CURATOR_DELEGATE);
    }

    public void changePermission(RepresentativeScope scope, String newStatus) {
        this.permissionScope = scope;
        this.status = newStatus;
    }

    @PrePersist
    void onCreate() {
        this.assignedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getInstitutionId() {
        return institutionId;
    }

    public UUID getUserId() {
        return userId;
    }

    public RepresentativeScope getPermissionScope() {
        return permissionScope;
    }

    public String getStatus() {
        return status;
    }

    public UUID getAssignedById() {
        return assignedById;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }
}
