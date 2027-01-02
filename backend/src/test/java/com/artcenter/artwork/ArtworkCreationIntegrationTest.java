package com.artcenter.artwork;

import com.artcenter.artwork.application.ArtworkDraftPort;
import com.artcenter.artwork.application.ArtworkDraftView;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ArtworkCreationIntegrationTest {

    private static final String URL = "/api/v1/artworks";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ArtworkRepository artworkRepository;

    @Autowired
    private ArtworkDraftPort artworkDraftPort;

    @Autowired
    private EntityManager entityManager;

    private UserAccount createUser() {
        UUID id = UUID.randomUUID();
        UserAccount account = new UserAccount(
                id,
                "user-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Abebe",
                "Bikila",
                true,
                true,
                "ACTIVE"
        );
        return userAccountRepository.save(account);
    }

    private UserAccount createArtist() {
        UserAccount account = createUser();
        userRoleRepository.save(new UserRole(UUID.randomUUID(), account.getId(), "ARTIST", "ACTIVE"));
        return account;
    }

    private Map<String, Object> validBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", "Addis Dusk Study");
        body.put("medium", "Oil on Linen");
        body.put("dimensions", "90 x 120 cm");
        body.put("year", 2025);
        body.put("priceEtb", 48000);
        body.put("category", "Painting");
        body.put("description", "A study of dusk light.");
        body.put("imageUrl", "/images/artworks/art-01.jpg");
        body.put("creationDate", "2025-03-01");
        body.put("tags", List.of("abstract", "dusk"));
        return body;
    }

    private MvcResult postAs(UserAccount account, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post(URL)
                        .with(user(account.getEmail()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andReturn();
    }

    private UUID createdId(MvcResult result) throws Exception {
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private Artwork reload(UUID id) {
        entityManager.flush();
        entityManager.clear();
        return artworkRepository.findById(id).orElseThrow();
    }

    @Test
    void approvedArtistCreatesDraftThroughFullStack() throws Exception {
        UserAccount artist = createArtist();
        Map<String, Object> body = validBody();
        body.put("tags", List.of("Abstract", " dusk "));

        MvcResult result = mockMvc.perform(post(URL)
                        .with(user(artist.getEmail()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lifecycleState").value("DRAFT"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.artistId").value(artist.getId().toString()))
                .andReturn();

        Artwork saved = reload(createdId(result));
        assertThat(saved.getArtistId()).isEqualTo(artist.getId());
        assertThat(saved.getLifecycleState()).isEqualTo(LifecycleState.DRAFT);
        assertThat(saved.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(saved.getTitle()).isEqualTo("Addis Dusk Study");
        assertThat(saved.getYearCreated()).isEqualTo(2025);
        assertThat(saved.getCreationDate()).hasToString("2025-03-01");
        assertThat(saved.getPriceEtb()).isEqualByComparingTo("48000");
        assertThat(saved.getArtistName()).startsWith("user-");
        assertThat(saved.getTags()).containsExactlyInAnyOrder("abstract", "dusk");
    }

    @Test
    void approvedArtistPublishesWithoutAnAdministrativeApprovalStep() throws Exception {
        UserAccount artist = createArtist();
        UUID artworkId = createdId(postAs(artist, validBody()));

        mockMvc.perform(post(URL + "/" + artworkId + "/publish")
                        .with(user(artist.getEmail()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"PUBLIC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lifecycleState").value("PUBLISHED"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"));

        Artwork published = reload(artworkId);
        assertThat(published.getLifecycleState()).isEqualTo(LifecycleState.PUBLISHED);
        assertThat(published.getVisibility()).isEqualTo(Visibility.PUBLIC);
    }

    @Test
    void userWithoutArtistRoleGets403AndNothingIsPersisted() throws Exception {
        UserAccount buyer = createUser();
        long before = artworkRepository.count();

        mockMvc.perform(post(URL)
                        .with(user(buyer.getEmail()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validBody())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTIST_APPROVAL_REQUIRED"));

        assertThat(artworkRepository.count()).isEqualTo(before);
    }

    @Test
    void artistRoleThatIsNotActiveGets403() throws Exception {
        UserAccount account = createUser();
        userRoleRepository.save(new UserRole(UUID.randomUUID(), account.getId(), "ARTIST", "SUSPENDED"));
        long before = artworkRepository.count();

        mockMvc.perform(post(URL)
                        .with(user(account.getEmail()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validBody())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTIST_APPROVAL_REQUIRED"));

        assertThat(artworkRepository.count()).isEqualTo(before);
    }

    @Test
    void ownerIsTheCallerEvenWhenBodyClaimsAnotherArtist() throws Exception {
        UserAccount artist = createArtist();
        UserAccount someoneElse = createUser();
        Map<String, Object> body = validBody();
        body.put("artistId", someoneElse.getId().toString());
        body.put("artistName", "Impostor");

        MvcResult result = postAs(artist, body);

        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        Artwork saved = reload(createdId(result));
        assertThat(saved.getArtistId()).isEqualTo(artist.getId());
        assertThat(saved.getArtistName()).isNotEqualTo("Impostor");
    }

    @Test
    void unauthenticatedRequestGets401AndNothingIsPersisted() throws Exception {
        long before = artworkRepository.count();

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validBody())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        assertThat(artworkRepository.count()).isEqualTo(before);
    }

    @Test
    void invalidPayloadGets400AndNothingIsPersisted() throws Exception {
        UserAccount artist = createArtist();
        long before = artworkRepository.count();
        Map<String, Object> body = validBody();
        body.put("title", "");

        mockMvc.perform(post(URL)
                        .with(user(artist.getEmail()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.title").exists());

        assertThat(artworkRepository.count()).isEqualTo(before);
    }

    @Test
    void draftAppearsInArt27PrivateDraftList() throws Exception {
        UserAccount artist = createArtist();
        UUID id = createdId(postAs(artist, validBody()));
        reload(id);

        List<ArtworkDraftView> drafts = artworkDraftPort.findPrivateDraftsByArtist(artist.getId());

        assertThat(drafts).extracting(ArtworkDraftView::id).contains(id);
    }

    @Test
    void twoDraftsCanShareTheSameTags() throws Exception {
        UserAccount artist = createArtist();
        Map<String, Object> body = validBody();
        body.put("tags", List.of("shared"));

        UUID first = createdId(postAs(artist, body));
        UUID second = createdId(postAs(artist, body));

        assertThat(first).isNotEqualTo(second);
        entityManager.flush();
        entityManager.clear();
        assertThat(artworkRepository.findById(first).orElseThrow().getTags()).containsExactly("shared");
        assertThat(artworkRepository.findById(second).orElseThrow().getTags()).containsExactly("shared");
    }

    @Test
    void duplicateTagsInRequestAreStoredOnce() throws Exception {
        UserAccount artist = createArtist();
        Map<String, Object> body = validBody();
        body.put("tags", List.of("Red", "red", " RED "));

        Artwork saved = reload(createdId(postAs(artist, body)));

        assertThat(saved.getTags()).containsExactly("red");
    }

    @Test
    void tenTagsArePersisted() throws Exception {
        UserAccount artist = createArtist();
        Map<String, Object> body = validBody();
        body.put("tags", IntStream.rangeClosed(1, 10).mapToObj(i -> "tag" + i).toList());

        Artwork saved = reload(createdId(postAs(artist, body)));

        assertThat(saved.getTags()).hasSize(10);
    }
        @Test
    void deletingArtworkCascadesToItsTags() throws Exception {
        UserAccount artist = createArtist();
        UUID id = createdId(postAs(artist, validBody()));
        reload(id);

        artworkRepository.deleteById(id);
        entityManager.flush();
        entityManager.clear();

        assertThat(artworkRepository.findById(id)).isEmpty();
        Integer tagRows = entityManager
                .createQuery("select count(t) from Artwork a join a.tags t where a.id = :id", Long.class)
                .setParameter("id", id)
                .getSingleResult()
                .intValue();
        assertThat(tagRows).isZero();
    }
        @Test
    void approvedArtistDraftCoexistsWithPendingApplicantDraft() throws Exception {
        UserAccount approvedArtist = createArtist();
        UserAccount pendingApplicant = createUser();

        UUID approvedDraftId = createdId(postAs(approvedArtist, validBody()));

        Artwork pendingDraft = Artwork.createPrivateDraft(
                UUID.randomUUID(),
                pendingApplicant.getId(),
                "Pending Applicant",
                "Pending Draft",
                "Watercolor",
                "20 x 30 cm",
                2024,
                new BigDecimal("1000"),
                null,
                null,
                "/images/artworks/art-01.jpg",
                false
        );
        artworkRepository.save(pendingDraft);
        entityManager.flush();
        entityManager.clear();

        List<ArtworkDraftView> approvedDrafts =
                artworkDraftPort.findPrivateDraftsByArtist(approvedArtist.getId());
        List<ArtworkDraftView> pendingDrafts =
                artworkDraftPort.findPrivateDraftsByArtist(pendingApplicant.getId());

        assertThat(approvedDrafts).extracting(ArtworkDraftView::id).containsExactly(approvedDraftId);
        assertThat(pendingDrafts).extracting(ArtworkDraftView::id).containsExactly(pendingDraft.getId());
        assertThat(approvedDrafts).extracting(ArtworkDraftView::id)
                .doesNotContain(pendingDraft.getId());
    }
}
