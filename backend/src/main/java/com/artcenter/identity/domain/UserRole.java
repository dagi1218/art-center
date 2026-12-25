package com.artcenter.identity.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Role assignment record matching V1__init.sql user_roles table.
 */
@Entity
@Table(name = "user_roles")
public class UserRole {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "role_type", nullable = false)
    private String roleType;

    @Column(name = "authorization_state", nullable = false)
    private String authorizationState = "ACTIVE";

    @Column(name = "granted_at", nullable = false, updatable = false)
    private Instant grantedAt;

    protected UserRole() {
    }

    public UserRole(UUID id, UUID userId, String roleType, String authorizationState) {
        this.id = id;
        this.userId = userId;
        this.roleType = roleType;
        this.authorizationState = authorizationState;
    }

    @PrePersist
    void onCreate() {
        this.grantedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getRoleType() {
        return roleType;
    }

    public String getAuthorizationState() {
        return authorizationState;
    }

    public void activate() {
        this.authorizationState = "ACTIVE";
    }

    public boolean isActive() {
        return "ACTIVE".equals(authorizationState);
    }

    public void changeAuthorizationState(String authorizationState) {
        this.authorizationState = authorizationState;
    }
}
