package com.artcenter.artwork.infrastructure;

import com.artcenter.artwork.domain.MediaAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MediaAssetRepository extends JpaRepository<MediaAsset, UUID> {

    List<MediaAsset> findByArtworkId(UUID artworkId);

    Optional<MediaAsset> findByIdAndArtworkId(UUID id, UUID artworkId);
}