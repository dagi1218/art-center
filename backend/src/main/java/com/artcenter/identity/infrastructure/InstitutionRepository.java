package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.VerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface InstitutionRepository extends JpaRepository<Institution, UUID> {
    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    List<Institution> findAllByOrderByCreatedAtDesc();

    List<Institution> findByVerificationStatusOrderByCreatedAtDesc(VerificationStatus verificationStatus);

    List<Institution> findByIdInOrderByCreatedAtDesc(Collection<UUID> ids);
}
