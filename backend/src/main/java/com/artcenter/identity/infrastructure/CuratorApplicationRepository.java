package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.CuratorApplication;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CuratorApplicationRepository extends JpaRepository<CuratorApplication, UUID> {
    boolean existsByApplicantIdAndStatus(UUID applicantId, ApplicationStatus status);

    Optional<CuratorApplication> findTopByApplicantIdOrderBySubmittedAtDesc(UUID applicantId);

    Page<CuratorApplication> findByStatus(ApplicationStatus status, Pageable pageable);
}
