package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.ArtistProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ArtistProfileRepository extends JpaRepository<ArtistProfile, UUID> {
}
