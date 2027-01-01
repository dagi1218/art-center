package com.artcenter.artwork;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.MediaAssetRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ArtworkMediaIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private ArtworkRepository artworkRepository;
    @Autowired private MediaAssetRepository mediaAssetRepository;
    @Autowired private EntityManager entityManager;

    private UserAccount createUser() {
        UUID id = UUID.randomUUID();
        UserAccount account = new UserAccount(id, "user-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000), "Abebe", "Bikila",
                true, true, "ACTIVE");
        return userAccountRepository.save(account);
    }

    private UserAccount createArtist() {
        UserAccount account = createUser();
        userRoleRepository.save(new UserRole(UUID.randomUUID(), account.getId(), "ARTIST", "ACTIVE"));
        return account;
    }

    private Artwork seedDraft(UserAccount artist) {
        Artwork artwork = Artwork.createDraft(UUID.randomUUID(), artist.getId(), "Artist", "T", "Oil",
                "10x10", 2024, null, new BigDecimal("100"), null, null,
                "/images/artworks/art-01.jpg", false, Set.of());
        return artworkRepository.save(artwork);
    }

    private static MockMultipartFile pngFile() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", out);
        return new MockMultipartFile("file", "a.png", "image/png", out.toByteArray());
    }

    @Test
    void ownerUploadsMediaThroughFullStack() throws Exception {
        UserAccount artist = createArtist();
        Artwork artwork = seedDraft(artist);

        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", artwork.getId())
                        .file(pngFile())
                        .with(user(artist.getEmail())))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();
        List<?> assets = mediaAssetRepository.findByArtworkId(artwork.getId());
        assertThat(assets).hasSize(1);
        Artwork reloaded = artworkRepository.findById(artwork.getId()).orElseThrow();
        assertThat(reloaded.getImageUrl()).contains("/api/v1/artworks/" + artwork.getId() + "/media/");
    }

    @Test
    void nonOwnerCannotUploadToAnotherArtistsDraft() throws Exception {
        UserAccount owner = createArtist();
        UserAccount other = createArtist();
        Artwork artwork = seedDraft(owner);

        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", artwork.getId())
                        .file(pngFile())
                        .with(user(other.getEmail())))
                .andExpect(status().isForbidden());
        assertThat(mediaAssetRepository.findByArtworkId(artwork.getId())).isEmpty();
    }

    @Test
    void draftMediaIsReadableByOwnerButNotByStranger() throws Exception {
        UserAccount owner = createArtist();
        UserAccount stranger = createArtist();
        Artwork artwork = seedDraft(owner);

        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", artwork.getId())
                        .file(pngFile())
                        .with(user(owner.getEmail())))
                .andExpect(status().isCreated());

        entityManager.flush();
        entityManager.clear();
        UUID assetId = mediaAssetRepository.findByArtworkId(artwork.getId()).get(0).getId();

        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", artwork.getId(), assetId)
                        .with(user(owner.getEmail())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", artwork.getId(), assetId)
                        .with(user(stranger.getEmail())))
                .andExpect(status().isForbidden());
    }
}