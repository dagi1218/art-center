package com.artcenter.artwork.infrastructure;

import com.artcenter.artwork.domain.ArtworkReviewStatus;
import com.artcenter.artwork.domain.ArtworkSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ArtworkSubmissionRepository extends JpaRepository<ArtworkSubmission, UUID> {
    List<ArtworkSubmission> findAllByOwnerIdOrderByCreatedAtDesc(UUID ownerId);
    List<ArtworkSubmission> findAllByStatusOrderByCreatedAtAsc(ArtworkReviewStatus status);
}
