package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRoleRepository extends JpaRepository<UserRole, UUID> {
    List<UserRole> findAllByUserIdAndAuthorizationState(UUID userId, String authorizationState);

    Optional<UserRole> findByUserIdAndRoleType(UUID userId, String roleType);
}
