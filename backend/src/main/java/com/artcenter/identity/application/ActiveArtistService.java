package com.artcenter.identity.application;

import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ActiveArtistService implements ActiveArtistPort {
    private final UserRoleRepository roles;

    public ActiveArtistService(UserRoleRepository roles) { this.roles = roles; }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveArtist(UUID userId) {
        return roles.findByUserIdAndRoleType(userId, "ARTIST").map(role -> role.isActive()).orElse(false);
    }
}
