package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.InstitutionRepresentative;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InstitutionRepresentativeRepository extends JpaRepository<InstitutionRepresentative, UUID> {
    Optional<InstitutionRepresentative> findByInstitutionIdAndUserIdAndStatus(
            UUID institutionId,
            UUID userId,
            String status
    );

    List<InstitutionRepresentative> findAllByUserIdAndStatus(UUID userId, String status);
}
