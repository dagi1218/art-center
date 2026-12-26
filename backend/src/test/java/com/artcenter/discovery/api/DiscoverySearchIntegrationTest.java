package com.artcenter.discovery.api;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.InstitutionType;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DiscoverySearchIntegrationTest {

    private static final String SEARCH_URL = "/api/v1/discovery/search";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ArtistProfileRepository artistProfileRepository;

    @Autowired
    private ArtistApplicationRepository artistApplicationRepository;

    @Autowired
    private ArtworkRepository artworkRepository;

    @Autowired
    private InstitutionRepository institutionRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void anonymousSearchReturnsPublicMatchesAndNeverExposesHiddenContent() throws Exception {
        UserAccount publicArtist = createUser("public-artist");
        grantArtistRole(publicArtist, "ACTIVE");
        artistProfileRepository.save(new ArtistProfile(
                publicArtist.getId(),
                "Public Dawn Waters Artist",
                "Public headline",
                "Public artist biography.",
                "Addis Ababa",
                "Oil",
                null,
                List.of(),
                List.of()
        ));

        UserAccount privateArtist = createUser("private-artist");
        grantArtistRole(privateArtist, "ACTIVE");
        ArtistProfile privateProfile = new ArtistProfile(
                privateArtist.getId(),
                "Hidden Dawn Waters Artist",
                null,
                "PRIVATE_PROFILE_SECRET",
                "Hidden location",
                "Hidden medium",
                null,
                List.of(),
                List.of()
        );
        privateProfile.updateDetails(null, null, null, null, null, null, null, null, "PRIVATE");
        artistProfileRepository.save(privateProfile);

        UserAccount suspendedArtist = createUser("suspended-artist");
        grantArtistRole(suspendedArtist, "SUSPENDED");
        artistProfileRepository.save(new ArtistProfile(
                suspendedArtist.getId(),
                "Suspended Dawn Waters Artist",
                null,
                "INACTIVE_PROFILE_SECRET",
                null,
                null,
                null,
                List.of(),
                List.of()
        ));

        createArtwork(
                "Dawn Waters Study",
                "Public artwork description.",
                "/public-artwork.jpg",
                LifecycleState.PUBLISHED,
                Visibility.PUBLIC
        );
        createArtwork(
                "Hidden Dawn Waters Draft",
                "PRIVATE_ARTWORK_SECRET",
                "/private-artwork.jpg",
                LifecycleState.DRAFT,
                Visibility.PRIVATE
        );
        createArtwork(
                "Unlisted Dawn Waters Study",
                "UNLISTED_ARTWORK_SECRET",
                "/unlisted-artwork.jpg",
                LifecycleState.PUBLISHED,
                Visibility.UNLISTED
        );

        UserAccount institutionOwner = createUser("institution-owner");
        Institution visibleInstitution = institutionRepository.save(new Institution(
                UUID.randomUUID(),
                "Dawn Waters Gallery",
                InstitutionType.GALLERY,
                "Addis Ababa",
                "Public institution description.",
                null,
                institutionOwner.getId()
        ));
        Institution revokedInstitution = institutionRepository.save(new Institution(
                UUID.randomUUID(),
                "Revoked Dawn Waters Gallery",
                InstitutionType.MUSEUM,
                "Hidden location",
                "REVOKED_INSTITUTION_SECRET",
                null,
                institutionOwner.getId()
        ));
        entityManager.flush();
        entityManager.createNativeQuery(
                        "UPDATE institutions SET verification_status = 'REVOKED' WHERE id = :id"
                )
                .setParameter("id", revokedInstitution.getId())
                .executeUpdate();

        String response = mockMvc.perform(get(SEARCH_URL)
                        .param("q", "dawn waters")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].contentType").value("ARTWORK"))
                .andExpect(jsonPath("$.items[0].title").value("Dawn Waters Study"))
                .andExpect(jsonPath("$.items[0].imageUrl").value("/public-artwork.jpg"))
                .andExpect(jsonPath("$.items[1].contentType").value("ARTIST"))
                .andExpect(jsonPath("$.items[1].title").value("Public Dawn Waters Artist"))
                .andExpect(jsonPath("$.items[2].contentType").value("INSTITUTION"))
                .andExpect(jsonPath("$.items[2].id").value(visibleInstitution.getId().toString()))
                .andExpect(jsonPath("$.items[2].verificationStatus").value("UNVERIFIED"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(response)
                .doesNotContain("Hidden Dawn Waters Artist")
                .doesNotContain("PRIVATE_PROFILE_SECRET")
                .doesNotContain("Suspended Dawn Waters Artist")
                .doesNotContain("INACTIVE_PROFILE_SECRET")
                .doesNotContain("PRIVATE_ARTWORK_SECRET")
                .doesNotContain("UNLISTED_ARTWORK_SECRET")
                .doesNotContain("Revoked Dawn Waters Gallery")
                .doesNotContain("REVOKED_INSTITUTION_SECRET");

        mockMvc.perform(get(SEARCH_URL).param("q", "private_profile_secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(get(SEARCH_URL).param("q", "private_artwork_secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(get(SEARCH_URL).param("q", "unlisted_artwork_secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(get(SEARCH_URL).param("q", "revoked_institution_secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void approvedArtistWithoutSavedProfileCanBeFoundFromItsPublicProfileFallback() throws Exception {
        UserAccount artist = createUser("fallback-artist");
        grantArtistRole(artist, "ACTIVE");
        ArtistApplication approvedApplication = new ArtistApplication(
                UUID.randomUUID(),
                artist.getId(),
                "Approved Fallback Artist",
                "Bahir Dar",
                "Watercolor",
                null,
                List.of(),
                "Fallback profile searchable statement.",
                true,
                null
        );
        approvedApplication.approve(UUID.randomUUID(), null);
        artistApplicationRepository.save(approvedApplication);

        mockMvc.perform(get(SEARCH_URL)
                        .param("q", "searchable statement")
                        .param("type", "ARTISTS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].contentType").value("ARTIST"))
                .andExpect(jsonPath("$.items[0].title").value("Approved Fallback Artist"))
                .andExpect(jsonPath("$.items[0].location").value("Bahir Dar"));
    }

    @Test
    void activeArtistAccountWithoutAnApplicationUsesItsPublicSeedProfile() throws Exception {
        UserAccount artist = createUser("public-seed");
        grantArtistRole(artist, "ACTIVE");

        mockMvc.perform(get(SEARCH_URL)
                        .param("q", "search fixture")
                        .param("type", "ARTISTS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].contentType").value("ARTIST"))
                .andExpect(jsonPath("$.items[0].title").value("Search Fixture"))
                .andExpect(jsonPath("$.items[0].snippet").value(nullValue()))
                .andExpect(jsonPath("$.items[0].location").value(nullValue()));
    }

    @Test
    void globalPageCanContinueWithinAnArtistCategoryAcrossRepositoryPages() throws Exception {
        createArtwork(
                "Crosspage Search Artwork",
                null,
                "/crosspage.jpg",
                LifecycleState.PUBLISHED,
                Visibility.PUBLIC
        );
        for (int index = 1; index <= 3; index++) {
            UserAccount artist = createUser("crosspage-artist-" + index);
            grantArtistRole(artist, "ACTIVE");
            artistProfileRepository.save(new ArtistProfile(
                    artist.getId(),
                    "Crosspage Search Artist " + index,
                    null,
                    null,
                    null,
                    null,
                    null,
                    List.of(),
                    List.of()
            ));
        }

        String firstPage = mockMvc.perform(get(SEARCH_URL)
                        .param("q", "crosspage search")
                        .param("size", "2")
                        .param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].contentType").value("ARTWORK"))
                .andExpect(jsonPath("$.items[1].contentType").value("ARTIST"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String firstPageArtistId = objectMapper.readTree(firstPage).at("/items/1/id").asText();

        String secondPage = mockMvc.perform(get(SEARCH_URL)
                        .param("q", "crosspage search")
                        .param("size", "2")
                        .param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].contentType").value("ARTIST"))
                .andExpect(jsonPath("$.items[1].contentType").value("ARTIST"))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode secondPageItems = objectMapper.readTree(secondPage).path("items");
        assertThat(List.of(secondPageItems.get(0).path("id").asText(), secondPageItems.get(1).path("id").asText()))
                .doesNotContain(firstPageArtistId);
    }

    @Test
    void pagesAcrossCategoriesAndHandlesEmptyInvalidAndUnmatchedQueries() throws Exception {
        UserAccount artist = createUser("paged-artist");
        grantArtistRole(artist, "ACTIVE");
        artistProfileRepository.save(new ArtistProfile(
                artist.getId(), "Pageable Search Artist", null, null, null, null, null, List.of(), List.of()
        ));
        createArtwork(
                "Pageable Search Artwork",
                null,
                "/pageable.jpg",
                LifecycleState.PUBLISHED,
                Visibility.PUBLIC
        );
        UserAccount owner = createUser("paged-institution");
        institutionRepository.save(new Institution(
                UUID.randomUUID(),
                "Pageable Search Institution",
                InstitutionType.ART_SPACE,
                "Addis Ababa",
                "A public institution description.",
                null,
                owner.getId()
        ));

        mockMvc.perform(get(SEARCH_URL).param("q", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get(SEARCH_URL).param("q", "no matching result"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalPages").value(0));
        mockMvc.perform(get(SEARCH_URL)
                        .param("q", "pageable search")
                        .param("size", "1")
                        .param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].contentType").value("INSTITUTION"))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.totalPages").value(3));
        mockMvc.perform(get(SEARCH_URL).param("q", "x").param("type", "EXHIBITIONS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SEARCH_TYPE"));
        mockMvc.perform(get(SEARCH_URL).param("q", "x".repeat(201)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SEARCH_QUERY"));
        mockMvc.perform(get(SEARCH_URL).param("q", "x").param("page", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SEARCH_PAGINATION"));
        mockMvc.perform(get(SEARCH_URL).param("q", "x").param("size", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SEARCH_PAGINATION"));
    }

    private UserAccount createUser(String prefix) {
        UUID id = UUID.randomUUID();
        return userAccountRepository.save(new UserAccount(
                id,
                prefix + "-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Search",
                "Fixture",
                true,
                true,
                "ACTIVE"
        ));
    }

    private void grantArtistRole(UserAccount artist, String state) {
        userRoleRepository.save(new UserRole(UUID.randomUUID(), artist.getId(), "ARTIST", state));
    }

    private void createArtwork(
            String title,
            String description,
            String imageUrl,
            LifecycleState lifecycleState,
            Visibility visibility
    ) {
        Artwork artwork = artworkRepository.save(Artwork.createDraft(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Search Artist",
                title,
                "Oil",
                "30 x 40 cm",
                2026,
                LocalDate.of(2026, 1, 1),
                new BigDecimal("5000"),
                "Painting",
                description,
                imageUrl,
                true,
                java.util.Set.of("search")
        ));
        entityManager.flush();
        entityManager.createNativeQuery(
                        "UPDATE artworks SET lifecycle_state = :lifecycleState, visibility = :visibility "
                                + "WHERE id = :id"
                )
                .setParameter("lifecycleState", lifecycleState.name())
                .setParameter("visibility", visibility.name())
                .setParameter("id", artwork.getId())
                .executeUpdate();
    }
}
