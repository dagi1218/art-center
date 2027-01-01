package com.artcenter.discovery.api;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.discovery.infrastructure.FollowingRelationshipRepository;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.InstitutionType;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FollowingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ArtistProfileRepository artistProfileRepository;

    @Autowired
    private InstitutionRepository institutionRepository;

    @Autowired
    private ArtworkRepository artworkRepository;

    @Autowired
    private FollowingRelationshipRepository followingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    private UserAccount follower;

    @BeforeEach
    void setUp() {
        follower = createUser("follower");
        when(currentUserPort.requireCurrentUser()).thenReturn(
                new AuthenticatedUserSummary(follower.getId(), follower.getEmail(), true, true, "ACTIVE", Set.of("BUYER"))
        );
    }

    @Test
    void anonymousRequestsCannotReadFollowingOrFeed() throws Exception {
        mockMvc.perform(get("/api/v1/following"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/feed"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void followsUnfollowsAndListsAllSupportedProfessionalProfilesIdempotently() throws Exception {
        UserAccount artist = createArtist("artist", true);
        UserAccount curator = createUser("curator");
        userRoleRepository.save(new UserRole(UUID.randomUUID(), curator.getId(), "CURATOR", "ACTIVE"));
        Institution institution = institutionRepository.save(new Institution(
                UUID.randomUUID(),
                "Open Gallery",
                InstitutionType.GALLERY,
                "Addis Ababa",
                "Public institutional profile",
                null,
                follower.getId()
        ));

        follow("ARTIST", artist.getId(), 200);
        follow("ARTIST", artist.getId(), 200);
        follow("CURATOR", curator.getId(), 200);
        follow("INSTITUTION", institution.getId(), 200);

        assertThat(followingRepository.count()).isEqualTo(3);
        mockMvc.perform(get("/api/v1/following")
                        .with(user(follower.getId().toString()).roles("BUYER"))
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        unfollow("ARTIST", artist.getId());
        unfollow("ARTIST", artist.getId());
        unfollow("CURATOR", curator.getId());
        unfollow("INSTITUTION", institution.getId());
        assertThat(followingRepository.count()).isZero();
    }

    @Test
    void rejectsSelfFollowUnsupportedTypesAndIneligibleProfiles() throws Exception {
        createArtistAccount(follower, true);
        follow("ARTIST", follower.getId(), 400);
        follow("UNSUPPORTED", UUID.randomUUID(), 400);
        follow("ARTIST", createUser("buyer-only").getId(), 404);
        UserAccount privateArtist = createArtist("private-artist", false);
        follow("ARTIST", privateArtist.getId(), 404);
        assertThat(followingRepository.count()).isZero();
    }

    @Test
    void feedIncludesOnlyFollowedPublicUnrestrictedArtistActivityAndPaginates() throws Exception {
        UserAccount followedArtist = createArtist("followed", true);
        UserAccount otherArtist = createArtist("not-followed", true);
        follow("ARTIST", followedArtist.getId(), 200);

        Artwork first = saveArtwork(followedArtist, "First public work", Visibility.PUBLIC, false);
        Artwork second = saveArtwork(followedArtist, "Second public work", Visibility.PUBLIC, false);
        saveArtwork(followedArtist, "Private work", Visibility.PRIVATE, false);
        Artwork unlisted = saveArtwork(followedArtist, "Unlisted work", Visibility.PUBLIC, false);
        artworkRepository.flush();
        jdbcTemplate.update("UPDATE artworks SET visibility = 'UNLISTED' WHERE id = ?", unlisted.getId());
        saveArtwork(followedArtist, "Restricted work", Visibility.PUBLIC, true);
        saveArtwork(otherArtist, "Unfollowed public work", Visibility.PUBLIC, false);
        artworkRepository.flush();
        jdbcTemplate.update(
                "UPDATE artworks SET updated_at = CASE WHEN id = ? THEN TIMESTAMP '2026-01-02 00:00:00' ELSE TIMESTAMP '2026-01-01 00:00:00' END WHERE id IN (?, ?)",
                second.getId(),
                first.getId(),
                second.getId()
        );

        mockMvc.perform(get("/api/v1/feed")
                        .with(user(follower.getId().toString()).roles("BUYER"))
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].targetId").value(second.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/v1/feed")
                        .with(user(follower.getId().toString()).roles("BUYER"))
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].targetId").value(first.getId().toString()));

        ArtistProfile privateProfile = artistProfileRepository.findById(followedArtist.getId()).orElseThrow();
        privateProfile.updateDetails(null, null, null, null, null, null, null, null, "PRIVATE");
        artistProfileRepository.save(privateProfile);
        mockMvc.perform(get("/api/v1/feed")
                        .with(user(follower.getId().toString()).roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        privateProfile.updateDetails(null, null, null, null, null, null, null, null, "PUBLIC");
        artistProfileRepository.save(privateProfile);
        UserRole artistRole = userRoleRepository.findByUserIdAndRoleType(followedArtist.getId(), "ARTIST")
                .orElseThrow();
        artistRole.changeAuthorizationState("SUSPENDED");
        userRoleRepository.save(artistRole);
        mockMvc.perform(get("/api/v1/feed")
                        .with(user(follower.getId().toString()).roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void emptyFeedAndInvalidPaginationAreHandled() throws Exception {
        mockMvc.perform(get("/api/v1/feed")
                        .with(user(follower.getId().toString()).roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/feed")
                        .with(user(follower.getId().toString()).roles("BUYER"))
                        .param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void feedIncludesAnActiveArtistWithNoOptionalProfile() throws Exception {
        UserAccount artistWithoutProfile = createUser("artist-without-profile");
        userRoleRepository.save(new UserRole(
                UUID.randomUUID(), artistWithoutProfile.getId(), "ARTIST", "ACTIVE"
        ));
        follow("ARTIST", artistWithoutProfile.getId(), 200);
        Artwork artwork = saveArtwork(artistWithoutProfile, "Public work without profile", Visibility.PUBLIC, false);

        mockMvc.perform(get("/api/v1/feed")
                        .with(user(follower.getId().toString()).roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].targetId").value(artwork.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    private void follow(String accountType, UUID accountId, int expectedStatus) throws Exception {
        mockMvc.perform(post("/api/v1/accounts/{type}/{id}/follow", accountType, accountId)
                        .with(user(follower.getId().toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().is(expectedStatus));
    }

    private void unfollow(String accountType, UUID accountId) throws Exception {
        mockMvc.perform(delete("/api/v1/accounts/{type}/{id}/follow", accountType, accountId)
                        .with(user(follower.getId().toString()).roles("BUYER")))
                .andExpect(status().isNoContent());
    }

    private UserAccount createUser(String label) {
        String unique = label + "-" + UUID.randomUUID();
        return userAccountRepository.save(new UserAccount(
                UUID.randomUUID(),
                unique + "@example.test",
                null,
                label,
                "Professional",
                true,
                true,
                "ACTIVE"
        ));
    }

    private UserAccount createArtist(String label, boolean publicProfile) {
        UserAccount artist = createUser(label);
        createArtistAccount(artist, publicProfile);
        return artist;
    }

    private void createArtistAccount(UserAccount artist, boolean publicProfile) {
        userRoleRepository.save(new UserRole(UUID.randomUUID(), artist.getId(), "ARTIST", "ACTIVE"));
        ArtistProfile profile = new ArtistProfile(
                artist.getId(),
                artist.getFirstName() + " " + artist.getLastName(),
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of()
        );
        if (!publicProfile) {
            profile.updateDetails(null, null, null, null, null, null, null, null, "PRIVATE");
        }
        artistProfileRepository.save(profile);
    }

    private Artwork saveArtwork(UserAccount artist, String title, Visibility visibility, boolean restricted) {
        Artwork artwork = Artwork.createDraft(
                UUID.randomUUID(),
                artist.getId(),
                artist.getFirstName() + " " + artist.getLastName(),
                title,
                "Oil",
                "20 x 20 cm",
                2026,
                LocalDate.of(2026, 1, 1),
                BigDecimal.TEN,
                "Painting",
                "Artwork description",
                "/artwork.jpg",
                true,
                Set.of()
        );
        if (visibility != Visibility.PRIVATE) {
            artwork.publish(visibility);
        }
        if (restricted) {
            artwork.setAdministrativeRestriction(true, "Test restriction");
        }
        return artworkRepository.save(artwork);
    }
}
