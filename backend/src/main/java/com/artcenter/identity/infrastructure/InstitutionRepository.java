package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.InstitutionType;
import com.artcenter.identity.domain.VerificationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InstitutionRepository extends JpaRepository<Institution, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Institution i where i.id = :id")
    Optional<Institution> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    List<Institution> findAllByOrderByCreatedAtDesc();

    List<Institution> findByVerificationStatusOrderByCreatedAtDesc(VerificationStatus verificationStatus);

    Page<Institution> findByVerificationStatus(VerificationStatus verificationStatus, Pageable pageable);

    List<Institution> findByIdInOrderByCreatedAtDesc(Collection<UUID> ids);

    @Query(
            value = """
                    SELECT i FROM Institution i
                    WHERE i.verificationStatus <> com.artcenter.identity.domain.VerificationStatus.REVOKED
                      AND (:institutionType IS NULL OR i.institutionType = :institutionType)
                      AND (
                        LOCATE(:query, LOWER(i.name)) > 0
                        OR LOCATE(:query, LOWER(i.location)) > 0
                        OR LOCATE(:query, LOWER(i.description)) > 0
                      )
                    ORDER BY
                      CASE WHEN :sortOrder = 'OLDEST' THEN i.createdAt END ASC,
                      CASE WHEN :sortOrder = 'NEWEST' THEN i.createdAt END DESC,
                      CASE WHEN :sortOrder = 'CATEGORY_ASC' THEN i.institutionType END ASC,
                      CASE WHEN :sortOrder = 'RELEVANCE' THEN i.updatedAt END DESC,
                      i.id ASC
                    """,
            countQuery = """
                    SELECT COUNT(i) FROM Institution i
                    WHERE i.verificationStatus <> com.artcenter.identity.domain.VerificationStatus.REVOKED
                      AND (:institutionType IS NULL OR i.institutionType = :institutionType)
                      AND (
                        LOCATE(:query, LOWER(i.name)) > 0
                        OR LOCATE(:query, LOWER(i.location)) > 0
                        OR LOCATE(:query, LOWER(i.description)) > 0
                      )
                    """
    )
    Page<Institution> searchPublic(
            @Param("query") String query,
            @Param("institutionType") InstitutionType institutionType,
            @Param("sortOrder") String sortOrder,
            Pageable pageable
    );
}
