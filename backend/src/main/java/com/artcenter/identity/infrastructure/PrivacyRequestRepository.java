package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.PrivacyRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PrivacyRequestRepository extends JpaRepository<PrivacyRequest, UUID> {
    List<PrivacyRequest> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<PrivacyRequest> findByIdAndUserId(UUID id, UUID userId);
}
