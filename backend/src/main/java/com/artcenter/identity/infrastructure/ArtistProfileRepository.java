package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.ArtistProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ArtistProfileRepository extends JpaRepository<ArtistProfile, UUID> {
    List<ArtistProfile> findAllByUserIdIn(Collection<UUID> userIds);

    @Query(
            value = """
                    SELECT public_artists."id",
                           public_artists."displayName",
                           public_artists."headline",
                           public_artists."primaryMedium",
                           public_artists."bio",
                           public_artists."location",
                           public_artists."createdAt",
                           public_artists."updatedAt"
                    FROM (
                    SELECT CAST(p.user_id AS VARCHAR(36)) AS "id",
                           p.display_name AS "displayName",
                           p.headline AS "headline",
                           p.primary_medium AS "primaryMedium",
                           p.bio AS "bio",
                           p.location AS "location",
                           p.created_at AS "createdAt",
                           p.updated_at AS "updatedAt"
                    FROM artist_profiles p
                    WHERE p.visibility = 'PUBLIC'
                      AND EXISTS (
                        SELECT 1 FROM user_roles r
                        WHERE r.user_id = p.user_id
                          AND r.role_type = 'ARTIST'
                          AND r.authorization_state = 'ACTIVE'
                      )
                      AND (:location IS NULL OR POSITION(LOWER(:location) IN LOWER(COALESCE(p.location, ''))) > 0)
                      AND (
                        POSITION(:query IN LOWER(COALESCE(p.display_name, ''))) > 0
                        OR POSITION(:query IN LOWER(COALESCE(p.headline, ''))) > 0
                        OR POSITION(:query IN LOWER(COALESCE(p.primary_medium, ''))) > 0
                        OR POSITION(:query IN LOWER(COALESCE(p.bio, ''))) > 0
                        OR POSITION(:query IN LOWER(COALESCE(p.location, ''))) > 0
                      )
                    UNION ALL
                    SELECT CAST(a.applicant_id AS VARCHAR(36)) AS "id",
                           a.display_name AS "displayName",
                           CAST(NULL AS VARCHAR(160)) AS "headline",
                           a.primary_medium AS "primaryMedium",
                           a.statement AS "bio",
                           a.location AS "location",
                           a.submitted_at AS "createdAt",
                           a.updated_at AS "updatedAt"
                    FROM artist_applications a
                    WHERE a.status = 'APPROVED'
                      AND EXISTS (
                        SELECT 1 FROM user_roles r
                        WHERE r.user_id = a.applicant_id
                          AND r.role_type = 'ARTIST'
                          AND r.authorization_state = 'ACTIVE'
                      )
                      AND NOT EXISTS (
                        SELECT 1 FROM artist_profiles p
                        WHERE p.user_id = a.applicant_id
                      )
                      AND (:location IS NULL OR POSITION(LOWER(:location) IN LOWER(COALESCE(a.location, ''))) > 0)
                      AND (
                        POSITION(:query IN LOWER(COALESCE(a.display_name, ''))) > 0
                        OR POSITION(:query IN LOWER(COALESCE(a.primary_medium, ''))) > 0
                        OR POSITION(:query IN LOWER(COALESCE(a.statement, ''))) > 0
                        OR POSITION(:query IN LOWER(COALESCE(a.location, ''))) > 0
                      )
                      UNION ALL
                      SELECT CAST(u.id AS VARCHAR(36)) AS "id",
                             TRIM(CONCAT(COALESCE(u.first_name, ''), ' ', COALESCE(u.last_name, ''))) AS "displayName",
                             CAST(NULL AS VARCHAR(160)) AS "headline",
                             CAST(NULL AS VARCHAR(80)) AS "primaryMedium",
                             CAST(NULL AS VARCHAR(2000)) AS "bio",
                             CAST(NULL AS VARCHAR(120)) AS "location",
                             u.created_at AS "createdAt",
                             u.updated_at AS "updatedAt"
                      FROM users u
                      WHERE EXISTS (
                          SELECT 1 FROM user_roles r
                          WHERE r.user_id = u.id
                            AND r.role_type = 'ARTIST'
                            AND r.authorization_state = 'ACTIVE'
                      )
                        AND NOT EXISTS (
                          SELECT 1 FROM artist_profiles p
                          WHERE p.user_id = u.id
                        )
                        AND NOT EXISTS (
                          SELECT 1 FROM artist_applications a
                          WHERE a.applicant_id = u.id
                            AND a.status = 'APPROVED'
                        )
                        AND :location IS NULL
                        AND POSITION(
                          :query IN LOWER(TRIM(CONCAT(COALESCE(u.first_name, ''), ' ', COALESCE(u.last_name, ''))))
                        ) > 0
                    ) public_artists
                    ORDER BY
                      CASE WHEN :sortOrder = 'OLDEST' THEN public_artists."createdAt" END ASC,
                      CASE WHEN :sortOrder = 'NEWEST' THEN public_artists."createdAt" END DESC,
                      CASE WHEN :sortOrder = 'RELEVANCE' THEN public_artists."updatedAt" END DESC,
                      public_artists."id" ASC
                    """,
            countQuery = """
                    SELECT COUNT(*)
                    FROM (
                      SELECT p.user_id
                      FROM artist_profiles p
                      WHERE p.visibility = 'PUBLIC'
                        AND (:location IS NULL OR POSITION(LOWER(:location) IN LOWER(COALESCE(p.location, ''))) > 0)
                        AND EXISTS (
                          SELECT 1 FROM user_roles r
                          WHERE r.user_id = p.user_id
                            AND r.role_type = 'ARTIST'
                            AND r.authorization_state = 'ACTIVE'
                        )
                        AND (
                          POSITION(:query IN LOWER(COALESCE(p.display_name, ''))) > 0
                          OR POSITION(:query IN LOWER(COALESCE(p.headline, ''))) > 0
                          OR POSITION(:query IN LOWER(COALESCE(p.primary_medium, ''))) > 0
                          OR POSITION(:query IN LOWER(COALESCE(p.bio, ''))) > 0
                          OR POSITION(:query IN LOWER(COALESCE(p.location, ''))) > 0
                        )
                      UNION ALL
                      SELECT a.applicant_id
                      FROM artist_applications a
                      WHERE a.status = 'APPROVED'
                        AND (:location IS NULL OR POSITION(LOWER(:location) IN LOWER(COALESCE(a.location, ''))) > 0)
                        AND EXISTS (
                          SELECT 1 FROM user_roles r
                          WHERE r.user_id = a.applicant_id
                            AND r.role_type = 'ARTIST'
                            AND r.authorization_state = 'ACTIVE'
                        )
                        AND NOT EXISTS (
                          SELECT 1 FROM artist_profiles p
                          WHERE p.user_id = a.applicant_id
                        )
                        AND (
                          POSITION(:query IN LOWER(COALESCE(a.display_name, ''))) > 0
                          OR POSITION(:query IN LOWER(COALESCE(a.primary_medium, ''))) > 0
                          OR POSITION(:query IN LOWER(COALESCE(a.statement, ''))) > 0
                          OR POSITION(:query IN LOWER(COALESCE(a.location, ''))) > 0
                        )
                      UNION ALL
                      SELECT u.id
                      FROM users u
                      WHERE EXISTS (
                          SELECT 1 FROM user_roles r
                          WHERE r.user_id = u.id
                            AND r.role_type = 'ARTIST'
                            AND r.authorization_state = 'ACTIVE'
                      )
                      AND :location IS NULL
                        AND NOT EXISTS (
                          SELECT 1 FROM artist_profiles p
                          WHERE p.user_id = u.id
                        )
                        AND NOT EXISTS (
                          SELECT 1 FROM artist_applications a
                          WHERE a.applicant_id = u.id
                            AND a.status = 'APPROVED'
                        )
                        AND POSITION(
                          :query IN LOWER(TRIM(CONCAT(COALESCE(u.first_name, ''), ' ', COALESCE(u.last_name, ''))))
                        ) > 0
                    ) public_artists
                    """,
            nativeQuery = true
    )
    Page<ArtistProfileSearchProjection> searchPublic(
            @Param("query") String query,
            @Param("location") String location,
            @Param("sortOrder") String sortOrder,
            Pageable pageable
    );
}
