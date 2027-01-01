package com.artcenter.nfr;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NfrAccessControlIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void privateMessagesStayHiddenFromAnonymousUsersAndNonParticipants() throws Exception {
        UserAccount sender = user("nfr-msg-a", "BUYER");
        UserAccount recipient = user("nfr-msg-b", "BUYER");
        UserAccount stranger = user("nfr-msg-c", "BUYER");
        Cookie senderCookie = NfrIntegrationSupport.accessCookie(mockMvc, sender.getEmail());
        Cookie recipientCookie = NfrIntegrationSupport.accessCookie(mockMvc, recipient.getEmail());
        Cookie strangerCookie = NfrIntegrationSupport.accessCookie(mockMvc, stranger.getEmail());

        mockMvc.perform(get("/api/v1/conversations"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientUserId\":\"" + recipient.getId() + "\"}"))
                .andExpect(status().isUnauthorized());

        MvcResult created = mockMvc.perform(post("/api/v1/conversations")
                        .cookie(senderCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientUserId\":\"" + recipient.getId() + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID conversationId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .get("id").asText());

        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                        .cookie(senderCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Private NFR message\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages").cookie(recipientCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("Private NFR message"));

        mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages").cookie(strangerCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CONVERSATION_ACCESS_DENIED"));
        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                        .cookie(strangerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Intrusion\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages"))
                .andExpect(status().isUnauthorized());

        MvcResult strangerInbox = mockMvc.perform(get("/api/v1/conversations").cookie(strangerCookie))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode inbox = objectMapper.readTree(strangerInbox.getResponse().getContentAsString());
        assertThat(inbox.isArray()).isTrue();
        assertThat(inbox.toString()).doesNotContain(conversationId.toString(), "Private NFR message");
    }

    @Test
    void draftsAndRestrictedArtworksStayHiddenFromAnonymousAndStrangerCallers() throws Exception {
        UserAccount artist = user("nfr-art-owner", "ARTIST");
        UserAccount stranger = user("nfr-art-stranger", "BUYER");
        Cookie ownerCookie = NfrIntegrationSupport.accessCookie(mockMvc, artist.getEmail());
        Cookie strangerCookie = NfrIntegrationSupport.accessCookie(mockMvc, stranger.getEmail());

        Artwork draft = NfrIntegrationSupport.seedDraft(artworkRepository, artist, "NFR Draft Work");
        Artwork published = NfrIntegrationSupport.publish(
                artworkRepository,
                NfrIntegrationSupport.seedDraft(artworkRepository, artist, "NFR Public Work"),
                Visibility.PUBLIC
        );
        Artwork restricted = NfrIntegrationSupport.publish(
                artworkRepository,
                NfrIntegrationSupport.seedDraft(artworkRepository, artist, "NFR Restricted Work"),
                Visibility.PUBLIC
        );
        restricted.restrictForModeration();
        artworkRepository.save(restricted);

        mockMvc.perform(get("/api/v1/artworks/" + draft.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + draft.getId()).cookie(strangerCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + draft.getId()).cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("NFR Draft Work"));

        mockMvc.perform(get("/api/v1/artworks/" + published.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("NFR Public Work"));

        mockMvc.perform(get("/api/v1/artworks/" + restricted.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + restricted.getId()).cookie(strangerCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artworks/" + restricted.getId()).cookie(ownerCookie))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/artworks/mine"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/artworks/mine").cookie(strangerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/artworks/mine").cookie(ownerCookie))
                .andExpect(status().isOk());
    }

    @Test
    void privateArtistProfilesAndAdminOperationsRejectUnauthorizedCallers() throws Exception {
        UserAccount artist = user("nfr-profile", "ARTIST");
        approveArtist(artist);
        UserAccount buyer = user("nfr-buyer", "BUYER");
        UserAccount admin = user("nfr-admin", "ADMIN");
        Cookie buyerCookie = NfrIntegrationSupport.accessCookie(mockMvc, buyer.getEmail());
        Cookie adminCookie = NfrIntegrationSupport.accessCookie(mockMvc, admin.getEmail());
        Cookie artistCookie = NfrIntegrationSupport.accessCookie(mockMvc, artist.getEmail());

        ArtistProfile profile = new ArtistProfile(
                artist.getId(),
                "NFR Hidden Artist",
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

        mockMvc.perform(get("/api/v1/artists/" + artist.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artists/" + artist.getId()).cookie(buyerCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/artists/" + artist.getId()).cookie(artistCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("NFR Hidden Artist"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phoneNumber").doesNotExist());

        mockMvc.perform(get("/api/v1/admin/audit-logs"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/audit-logs").cookie(buyerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/audit-logs").cookie(adminCookie))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/privacy/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health/dependencies").cookie(buyerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/observability/notification-generation/failures"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/observability/notification-generation/failures").cookie(buyerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/observability/notification-generation/failures").cookie(adminCookie))
                .andExpect(status().isOk());
    }

    private UserAccount user(String prefix, String role) {
        return NfrIntegrationSupport.createActiveUser(
                userAccountRepository,
                userRoleRepository,
                passwordEncoder,
                NfrIntegrationSupport.uniqueEmail(prefix),
                role
        );
    }

    private void approveArtist(UserAccount artist) {
        ArtistApplication application = new ArtistApplication(
                UUID.randomUUID(), artist.getId(), "NFR Artist", "Addis Ababa", "Oil",
                null, List.of(), "Approved artist profile for NFR access testing.", true, null);
        application.approve(UUID.randomUUID(), "Approved for NFR access testing.");
        artistApplicationRepository.save(application);
    }
}
