package com.artcenter.artwork.infrastructure;

import com.artcenter.artwork.domain.ArtworkStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ArtworkStatusHistoryRepository extends JpaRepository<ArtworkStatusHistory, UUID> {
    List<ArtworkStatusHistory> findAllByArtworkIdOrderByCreatedAtAsc(UUID artworkId);
}
