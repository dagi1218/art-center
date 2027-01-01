package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.ArtistInvitation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ArtistInvitationRepository extends JpaRepository<ArtistInvitation, UUID> {
    Optional<ArtistInvitation> findByToken(String token);

    List<ArtistInvitation> findAllByInvitedByIdOrderByCreatedAtDesc(UUID invitedById);

    List<ArtistInvitation> findAllByInviteeEmailIgnoreCaseOrderByCreatedAtDesc(String inviteeEmail);
}
