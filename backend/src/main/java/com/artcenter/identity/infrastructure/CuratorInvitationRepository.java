package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.CuratorInvitation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CuratorInvitationRepository extends JpaRepository<CuratorInvitation, UUID> {
    Optional<CuratorInvitation> findByToken(String token);

    List<CuratorInvitation> findAllByInvitedByIdOrderByCreatedAtDesc(UUID invitedById);

    List<CuratorInvitation> findAllByInviteeEmailIgnoreCaseOrderByCreatedAtDesc(String inviteeEmail);
}
