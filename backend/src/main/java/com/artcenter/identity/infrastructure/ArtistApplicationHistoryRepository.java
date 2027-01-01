package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.ArtistApplicationHistoryEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ArtistApplicationHistoryRepository extends JpaRepository<ArtistApplicationHistoryEntry, UUID> {
    List<ArtistApplicationHistoryEntry> findAllByApplicationIdOrderByCreatedAtAsc(UUID applicationId);
}
