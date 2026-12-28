package com.artcenter.artwork.infrastructure;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ArtworkRepository extends JpaRepository<Artwork, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Artwork a WHERE a.id = :id AND a.artistId = :artistId")
    Optional<Artwork> findByIdAndArtistIdForUpdate(@Param("id") UUID id, @Param("artistId") UUID artistId);

    List<Artwork> findAllByArtistIdOrderByUpdatedAtDesc(UUID artistId);

    List<Artwork> findByArtistIdAndLifecycleStateAndVisibilityOrderByUpdatedAtDesc(
            UUID artistId,
            LifecycleState lifecycleState,
            Visibility visibility
    );

    @Query("""
            SELECT a FROM Artwork a
            WHERE a.artistId IN :artistIds
              AND a.lifecycleState = com.artcenter.artwork.domain.LifecycleState.PUBLISHED
              AND a.visibility = com.artcenter.artwork.domain.Visibility.PUBLIC
              AND a.moderationRestricted = false
              AND a.administrativelyRestricted = false
            ORDER BY a.updatedAt DESC, a.id ASC
            """)
    Page<Artwork> findEligiblePublicActivityByArtistIdIn(
            @Param("artistIds") java.util.Set<UUID> artistIds,
            Pageable pageable
    );

    Optional<Artwork> findByIdAndArtistId(UUID id, UUID artistId);

    @Query(
            value = """
                    SELECT a
                    FROM Artwork a
                    WHERE a.lifecycleState = com.artcenter.artwork.domain.LifecycleState.PUBLISHED
                      AND a.visibility = com.artcenter.artwork.domain.Visibility.PUBLIC
                      AND a.moderationRestricted = false
                      AND a.administrativelyRestricted = false
                      AND (:medium IS NULL OR LOWER(a.medium) = LOWER(CAST(:medium AS string)))
                      AND (:category IS NULL OR LOWER(a.category) = LOWER(CAST(:category AS string)))
                      AND (:minPriceEtb IS NULL OR a.priceEtb >= :minPriceEtb)
                      AND (:maxPriceEtb IS NULL OR a.priceEtb <= :maxPriceEtb)
                      AND (:availability IS NULL OR LOWER(a.commercialStatus) = LOWER(CAST(:availability AS string)))
                      AND (
                        LOCATE(:query, LOWER(a.title)) > 0
                        OR LOCATE(:query, LOWER(a.artistName)) > 0
                        OR LOCATE(:query, LOWER(a.medium)) > 0
                        OR LOCATE(:query, LOWER(COALESCE(a.category, ''))) > 0
                        OR LOCATE(:query, LOWER(COALESCE(a.description, ''))) > 0
                        OR EXISTS (
                            SELECT tag FROM Artwork tagged
                            JOIN tagged.tags tag
                            WHERE tagged = a AND LOCATE(:query, LOWER(tag)) > 0
                        )
                      )
                    ORDER BY
                      CASE WHEN :sortOrder = 'OLDEST' THEN a.createdAt END ASC,
                      CASE WHEN :sortOrder = 'NEWEST' THEN a.createdAt END DESC,
                      CASE WHEN :sortOrder = 'PRICE_ASC' THEN a.priceEtb END ASC,
                      CASE WHEN :sortOrder = 'PRICE_DESC' THEN a.priceEtb END DESC,
                      CASE WHEN :sortOrder = 'CATEGORY_ASC' THEN a.category END ASC,
                      CASE WHEN :sortOrder = 'RELEVANCE' THEN a.updatedAt END DESC,
                      a.id ASC
                    """,
            countQuery = """
                    SELECT COUNT(a)
                    FROM Artwork a
                    WHERE a.lifecycleState = com.artcenter.artwork.domain.LifecycleState.PUBLISHED
                      AND a.visibility = com.artcenter.artwork.domain.Visibility.PUBLIC
                      AND a.moderationRestricted = false
                      AND a.administrativelyRestricted = false
                      AND (:medium IS NULL OR LOWER(a.medium) = LOWER(CAST(:medium AS string)))
                      AND (:category IS NULL OR LOWER(a.category) = LOWER(CAST(:category AS string)))
                      AND (:minPriceEtb IS NULL OR a.priceEtb >= :minPriceEtb)
                      AND (:maxPriceEtb IS NULL OR a.priceEtb <= :maxPriceEtb)
                      AND (:availability IS NULL OR LOWER(a.commercialStatus) = LOWER(CAST(:availability AS string)))
                      AND (
                        LOCATE(:query, LOWER(a.title)) > 0
                        OR LOCATE(:query, LOWER(a.artistName)) > 0
                        OR LOCATE(:query, LOWER(a.medium)) > 0
                        OR LOCATE(:query, LOWER(COALESCE(a.category, ''))) > 0
                        OR LOCATE(:query, LOWER(COALESCE(a.description, ''))) > 0
                        OR EXISTS (
                            SELECT tag FROM Artwork tagged
                            JOIN tagged.tags tag
                            WHERE tagged = a AND LOCATE(:query, LOWER(tag)) > 0
                        )
                      )
                    """
    )
    Page<Artwork> searchPublic(
            @Param("query") String query,
            @Param("medium") String medium,
            @Param("category") String category,
            @Param("minPriceEtb") BigDecimal minPriceEtb,
            @Param("maxPriceEtb") BigDecimal maxPriceEtb,
            @Param("availability") String availability,
            @Param("sortOrder") String sortOrder,
            Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Artwork a WHERE a.id = :artworkId")
    Optional<Artwork> findByIdForUpdate(
            @Param("artworkId") UUID artworkId
    );
}