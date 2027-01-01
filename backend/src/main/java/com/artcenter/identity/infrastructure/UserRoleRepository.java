package com.artcenter.identity.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.artcenter.identity.domain.UserRole;

public interface UserRoleRepository extends JpaRepository<UserRole, UUID> {
    List<UserRole> findAllByUserIdAndAuthorizationState(UUID userId, String authorizationState);

    List<UserRole> findAllByUserId(UUID userId);

    List<UserRole> findAllByUserIdInAndRoleTypeAndAuthorizationState(
            Collection<UUID> userIds,
            String roleType,
            String authorizationState
    );

    Optional<UserRole> findByUserIdAndRoleType(UUID userId, String roleType);
}
