package com.artcenter.artwork.infrastructure;

import com.artcenter.artwork.domain.SensitiveArtworkChange;
import com.artcenter.artwork.domain.SensitiveChangeStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SensitiveArtworkChangeRepository extends JpaRepository<SensitiveArtworkChange, UUID> {
    List<SensitiveArtworkChange> findAllByOwnerIdOrderByCreatedAtDesc(UUID ownerId);
    List<SensitiveArtworkChange> findAllByStatusOrderByCreatedAtAsc(SensitiveChangeStatus status);
}
