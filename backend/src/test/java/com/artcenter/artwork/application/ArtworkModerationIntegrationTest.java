package com.artcenter.artwork.application;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.sales.application.ArtworkInquiryService;
import com.artcenter.auction.application.AuctionService;
import com.artcenter.auction.application.BuyNowService;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class ArtworkModerationIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name",
                postgres::getDriverClassName);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @Autowired
    private ArtworkModerationService artworkModerationService;

    @Autowired
    private ArtworkRepository artworkRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    private UUID artistId;
    private UUID artworkId;
    private final UUID reportId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM auction_bids");
        jdbcTemplate.update("DELETE FROM idempotency_keys");
        jdbcTemplate.update("DELETE FROM auctions");
        jdbcTemplate.update("DELETE FROM media_assets");
        jdbcTemplate.update("DELETE FROM artworks");
        jdbcTemplate.update("DELETE FROM user_roles");
        jdbcTemplate.update("DELETE FROM users");

        artistId = UUID.randomUUID();
        artworkId = UUID.randomUUID();

        insertUser();
        insertPublishedArtwork();
    }

    private void insertUser() {
        jdbcTemplate.update("""
                INSERT INTO users (
                    id, email, first_name, last_name,
                    email_verified, phone_verified, account_status
                )
                VALUES (?, 'artist@test.com', 'Test', 'Artist',
                        TRUE, TRUE, 'ACTIVE')
                """,
                artistId);
    }

    private void insertPublishedArtwork() {
        jdbcTemplate.update("""
                INSERT INTO artworks (
                    id, artist_id, artist_name, title, medium,
                    dimensions, year_created, price_etb, image_url,
                    commercial_status, lifecycle_state, visibility,
                    authenticity_confirmed
                )
                VALUES (
                    ?, ?, 'Test Artist', 'Test Artwork', 'Oil',
                    '50x70 cm', 2025, 10000, 'https://example.com/art.jpg',
                    'Available', 'PUBLISHED', 'PUBLIC', TRUE
                )
                """,
                artworkId, artistId);
    }

    @Test
    void restrictingArtworkPersistsModerationStateAndRemovesPublicVisibility() {

        // Verify initial database state.
        assertThat(jdbcTemplate.queryForObject("""
                SELECT visibility
                FROM artworks
                WHERE id = ?
                """, String.class, artworkId))
                .isEqualTo("PUBLIC");

        assertThat(jdbcTemplate.queryForObject("""
                SELECT moderation_restricted
                FROM artworks
                WHERE id = ?
                """, Boolean.class, artworkId))
                .isFalse();

        // Execute the real moderation service.
        artworkModerationService.restrictArtwork(artworkId, reportId);

        // Verify persisted state directly in PostgreSQL.
        assertThat(jdbcTemplate.queryForObject("""
                SELECT moderation_restricted
                FROM artworks
                WHERE id = ?
                """, Boolean.class, artworkId))
                .isTrue();

        assertThat(jdbcTemplate.queryForObject("""
                SELECT visibility
                FROM artworks
                WHERE id = ?
                """, String.class, artworkId))
                .isEqualTo("PRIVATE");

        // Moderation restriction must not erase publication history.
        assertThat(jdbcTemplate.queryForObject("""
                SELECT lifecycle_state
                FROM artworks
                WHERE id = ?
                """, String.class, artworkId))
                .isEqualTo("PUBLISHED");

        // Verify that the repository can reload the persisted flag.
        Artwork reloaded = artworkRepository.findById(artworkId)
                .orElseThrow();

        assertThat(reloaded.isModerationRestricted()).isTrue();
        assertThat(reloaded.getVisibility().name()).isEqualTo("PRIVATE");

        // A restricted artwork must no longer satisfy public visibility filters.
        Integer publicCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM artworks
                WHERE id = ?
                  AND lifecycle_state = 'PUBLISHED'
                  AND visibility = 'PUBLIC'
                """,
                Integer.class, artworkId);

        assertThat(publicCount).isZero();
    }
}
