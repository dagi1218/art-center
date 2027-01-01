package com.artcenter.discovery.domain;

import com.artcenter.identity.application.ProfessionalAccountType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "following_relationships",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_following_relationship",
                columnNames = {"follower_id", "account_type", "account_id"}
        )
)
public class FollowingRelationship {

    @Id
    private UUID id;

    @Column(name = "follower_id", nullable = false)
    private UUID followerId;

    @Column(name = "account_type", nullable = false, length = 24)
    private String accountType;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FollowingRelationship() {
    }

    public FollowingRelationship(
            UUID id,
            UUID followerId,
            ProfessionalAccountType accountType,
            UUID accountId
    ) {
        this.id = id;
        this.followerId = followerId;
        this.accountType = accountType.name();
        this.accountId = accountId;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getFollowerId() {
        return followerId;
    }

    public String getAccountType() {
        return accountType;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
