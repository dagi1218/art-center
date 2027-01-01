package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ArtistApplicationRepository extends JpaRepository<ArtistApplication, UUID> {
    boolean existsByApplicantIdAndStatus(UUID applicantId, ApplicationStatus status);

    Optional<ArtistApplication> findByApplicantIdAndStatus(UUID applicantId, ApplicationStatus status);

    Optional<ArtistApplication> findTopByApplicantIdOrderBySubmittedAtDesc(UUID applicantId);

    Page<ArtistApplication> findByStatus(ApplicationStatus status, Pageable pageable);
}
