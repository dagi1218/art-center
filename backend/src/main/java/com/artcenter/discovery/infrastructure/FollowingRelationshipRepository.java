package com.artcenter.discovery.infrastructure;

import com.artcenter.discovery.domain.FollowingRelationship;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FollowingRelationshipRepository extends JpaRepository<FollowingRelationship, UUID> {
    boolean existsByFollowerIdAndAccountTypeAndAccountId(UUID followerId, String accountType, UUID accountId);

    Optional<FollowingRelationship> findByFollowerIdAndAccountTypeAndAccountId(
            UUID followerId,
            String accountType,
            UUID accountId
    );

    Page<FollowingRelationship> findAllByFollowerIdOrderByCreatedAtDescIdAsc(UUID followerId, Pageable pageable);

    List<FollowingRelationship> findAllByFollowerIdAndAccountType(UUID followerId, String accountType);
}
