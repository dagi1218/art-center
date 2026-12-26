package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.VerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface InstitutionRepository extends JpaRepository<Institution, UUID> {
    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    List<Institution> findAllByOrderByCreatedAtDesc();

    List<Institution> findByVerificationStatusOrderByCreatedAtDesc(VerificationStatus verificationStatus);

    List<Institution> findByIdInOrderByCreatedAtDesc(Collection<UUID> ids);

    @Query(
            value = """
                    SELECT i FROM Institution i
                    WHERE i.verificationStatus <> com.artcenter.identity.domain.VerificationStatus.REVOKED
                      AND (
                        LOCATE(:query, LOWER(i.name)) > 0
                        OR LOCATE(:query, LOWER(i.location)) > 0
                        OR LOCATE(:query, LOWER(i.description)) > 0
                      )
                    ORDER BY i.updatedAt DESC, i.id ASC
                    """,
            countQuery = """
                    SELECT COUNT(i) FROM Institution i
                    WHERE i.verificationStatus <> com.artcenter.identity.domain.VerificationStatus.REVOKED
                      AND (
                        LOCATE(:query, LOWER(i.name)) > 0
                        OR LOCATE(:query, LOWER(i.location)) > 0
                        OR LOCATE(:query, LOWER(i.description)) > 0
                      )
                    """
    )
    Page<Institution> searchPublic(@Param("query") String query, Pageable pageable);
}
