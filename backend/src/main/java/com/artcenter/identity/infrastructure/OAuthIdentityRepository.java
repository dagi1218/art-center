package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.OAuthIdentity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OAuthIdentityRepository extends JpaRepository<OAuthIdentity, UUID> {
    Optional<OAuthIdentity> findByProviderAndProviderSubject(String provider, String providerSubject);

    Optional<OAuthIdentity> findByUserIdAndProvider(UUID userId, String provider);
}
