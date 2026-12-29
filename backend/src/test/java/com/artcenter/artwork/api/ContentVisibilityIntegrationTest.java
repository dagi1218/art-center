package com.artcenter.artwork.api;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.MediaAsset;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.MediaAssetRepository;
import com.artcenter.common.ports.MediaStoragePort;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest(properties = {
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never",
        "artcenter.storage.provider=local"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ContentVisibilityIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private MockMvc mockMvc;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArtistProfileRepository artistProfileRepository;
    @Autowired private ArtworkRepository artworkRepository;
    @Autowired private MediaAssetRepository mediaAssetRepository;
    @Autowired private MediaStoragePort mediaStoragePort;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private EntityManager entityManager;

    @Test
    void publicAndUnlistedDirectLinksWorkWhileDraftArchivedAndRestrictedStayHidden() throws Exception {
        UserAccount artist = createUser("visibility-owner-" + UUID.randomUUID() + "@example.com", "ARTIST");
        UserAccount stranger = createUser("visibility-stranger-" + UUID.randomUUID() + "@example.com", "ARTIST");
        UserAccount admin = createUser("visibility-admin-" + UUID.randomUUID() + "@example.com", "ADMIN");
        Cookie ownerCookie = login(artist.getEmail());
        Cookie strangerCookie = login(stranger.getEmail());
        Cookie adminCookie = login(admin.getEmail());

        Artwork publicArtwork = publish(seedDraft(artist, "Public Visibility Work"), Visibility.PUBLIC);
        Artwork unlisted = publish(seedDraft(artist, "Unlisted Visibility Work"), Visibility.UNLISTED);
        Artwork draft = seedDraft(artist, "Draft Visibility Work");
        Artwork archived = publish(seedDraft(artist, "Archived Visibility Work"), Visibility.PUBLIC);
        archived.archive();
        artworkRepository.save(archived);
        Artwork restricted = publish(seedDraft(artist, "Restricted Visibility Work"), Visibility.PUBLIC);
        restricted.setAdministrativeRestriction(true, "Policy review");
        artworkRepository.save(restricted);
        Artwork moderated = publish(seedDraft(artist, "Moderated Visibility Work"), Visibility.PUBLIC);
        moderated.restrictForModeration();
        artworkRepository.save(moderated);
        entityManager.flush();

        mockMvc.perform(get("/api/v1/artworks/" + publicArtwork.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"));
        mockMvc.perform(get("/api/v1/artworks/" + unlisted.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("UNLISTED"));
        mockMvc.perform(get("/api/v1/artworks/" + draft.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + archived.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + restricted.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + moderated.getId()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/artworks/" + draft.getId()).cookie(strangerCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + archived.getId()).cookie(strangerCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + restricted.getId()).cookie(strangerCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + draft.getId()).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lifecycleState").value("DRAFT"));
        mockMvc.perform(get("/api/v1/artworks/" + archived.getId()).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lifecycleState").value("ARCHIVED"));
        mockMvc.perform(get("/api/v1/artworks/" + restricted.getId()).cookie(ownerCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/artworks/" + draft.getId()).cookie(adminCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/artworks/" + restricted.getId()).cookie(adminCookie))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/artworks/" + publicArtwork.getId() + "/status-history").cookie(strangerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/artworks/" + publicArtwork.getId() + "/status-history").cookie(ownerCookie))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/discovery/search").param("q", "Visibility Work"))
                .andDo(result -> {
                         if (result.getResolvedException() != null) {
                                result.getResolvedException().printStackTrace();
                        }
                })
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.title=='Public Visibility Work')]").exists())
                .andExpect(jsonPath("$.items[?(@.title=='Unlisted Visibility Work')]").doesNotExist())
                .andExpect(jsonPath("$.items[?(@.title=='Draft Visibility Work')]").doesNotExist())
                .andExpect(jsonPath("$.items[?(@.title=='Archived Visibility Work')]").doesNotExist())
                .andExpect(jsonPath("$.items[?(@.title=='Restricted Visibility Work')]").doesNotExist())
                .andExpect(jsonPath("$.items[?(@.title=='Moderated Visibility Work')]").doesNotExist());
    }

    @Test
    void mediaFollowsTheSameDirectAccessAndRestrictionRules() throws Exception {
        UserAccount artist = createUser("media-owner-" + UUID.randomUUID() + "@example.com", "ARTIST");
        UserAccount stranger = createUser("media-stranger-" + UUID.randomUUID() + "@example.com", "ARTIST");
        Cookie ownerCookie = login(artist.getEmail());
        Cookie strangerCookie = login(stranger.getEmail());

        Artwork publicArtwork = publish(seedDraft(artist, "Public Media Work"), Visibility.PUBLIC);
        Artwork unlisted = publish(seedDraft(artist, "Unlisted Media Work"), Visibility.UNLISTED);
        Artwork draft = seedDraft(artist, "Draft Media Work");
        Artwork archived = publish(seedDraft(artist, "Archived Media Work"), Visibility.PUBLIC);
        archived.archive();
        artworkRepository.save(archived);
        Artwork restricted = publish(seedDraft(artist, "Restricted Media Work"), Visibility.PUBLIC);
        restricted.setAdministrativeRestriction(true, "Policy review");
        artworkRepository.save(restricted);

        UUID publicAsset = storeMedia(publicArtwork);
        UUID unlistedAsset = storeMedia(unlisted);
        UUID draftAsset = storeMedia(draft);
        UUID archivedAsset = storeMedia(archived);
        UUID restrictedAsset = storeMedia(restricted);
        entityManager.flush();

        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", publicArtwork.getId(), publicAsset))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", unlisted.getId(), unlistedAsset))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", draft.getId(), draftAsset))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", draft.getId(), draftAsset).cookie(strangerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", draft.getId(), draftAsset).cookie(ownerCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", archived.getId(), archivedAsset))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", restricted.getId(), restrictedAsset))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", archived.getId(), archivedAsset).cookie(ownerCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", restricted.getId(), restrictedAsset).cookie(ownerCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", archived.getId(), archivedAsset).cookie(strangerCookie))
                .andExpect(status().isNotFound());
    }

    @Test
    void privateArtistProfilesStayHiddenFromAnonymousAndStrangerCallers() throws Exception {
        UserAccount artist = createUser("profile-owner-" + UUID.randomUUID() + "@example.com", "ARTIST");
        UserAccount stranger = createUser("profile-stranger-" + UUID.randomUUID() + "@example.com", "BUYER");
        Cookie ownerCookie = login(artist.getEmail());
        Cookie strangerCookie = login(stranger.getEmail());

        ArtistProfile profile = new ArtistProfile(
                artist.getId(),
                "Hidden Visibility Artist",
                "Private headline",
                "Private biography",
                "Addis Ababa",
                "Oil",
                null,
                List.of(),
                List.of()
        );
        profile.updateDetails(null, null, null, null, null, null, null, null, "PRIVATE");
        artistProfileRepository.save(profile);
        entityManager.flush();

        mockMvc.perform(get("/api/v1/artists/" + artist.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artists/" + artist.getId()).cookie(strangerCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artists/" + artist.getId()).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Hidden Visibility Artist"));
        mockMvc.perform(get("/api/v1/discovery/search").param("q", "Hidden Visibility Artist"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.title=='Hidden Visibility Artist')]").doesNotExist());
    }

    private UUID storeMedia(Artwork artwork) {
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        MediaStoragePort.StoredMedia stored = mediaStoragePort.store(
                "artworks/" + artwork.getId(),
                "a.png",
                "image/png",
                png
        );
        MediaAsset asset = mediaAssetRepository.save(
                MediaAsset.of(artwork.getId(), stored.objectKey(), stored.url(), "image/png", stored.sizeBytes())
        );
        return asset.getId();
    }

    private Artwork seedDraft(UserAccount artist, String title) {
        return artworkRepository.save(Artwork.createDraft(
                UUID.randomUUID(),
                artist.getId(),
                "Artist",
                title,
                "Oil",
                "10 x 10 cm",
                2024,
                LocalDate.of(2024, 1, 1),
                new BigDecimal("100"),
                "Painting",
                title,
                "/image.jpg",
                true,
                Set.of("visibility")
        ));
    }

    private Artwork publish(Artwork artwork, Visibility visibility) {
        artwork.publish(visibility);
        return artworkRepository.save(artwork);
    }

    private Cookie login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getCookie("artcenter_access");
    }

    private UserAccount createUser(String email, String role) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                email,
                "+2519" + String.format("%08d", Math.floorMod(id.hashCode(), 100_000_000)),
                "Abebe",
                "Bikila",
                true,
                true,
                "ACTIVE"
        );
        user.setPasswordHash(passwordEncoder.encode("StrongPassword123!"));
        userAccountRepository.save(user);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, role, "ACTIVE"));
        if (!"BUYER".equals(role)) {
            userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        }
        return user;
    }
}
