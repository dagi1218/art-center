package com.artcenter.identity.application;

import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ActiveCuratorService implements ActiveCuratorPort {
    private final UserRoleRepository roles;

    public ActiveCuratorService(UserRoleRepository roles) { this.roles = roles; }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveCurator(UUID userId) {
        return roles.findByUserIdAndRoleType(userId, "CURATOR")
                .map(role -> role.isActive())
                .orElse(false);
    }
}
