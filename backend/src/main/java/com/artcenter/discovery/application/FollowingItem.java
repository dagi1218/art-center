package com.artcenter.discovery.application;

import com.artcenter.discovery.domain.FollowingRelationship;

import java.time.Instant;
import java.util.UUID;

public record FollowingItem(
        String accountType,
        UUID accountId,
        Instant followedAt
) {
    public static FollowingItem from(FollowingRelationship relationship) {
        return new FollowingItem(
                relationship.getAccountType(),
                relationship.getAccountId(),
                relationship.getCreatedAt()
        );
    }
}
