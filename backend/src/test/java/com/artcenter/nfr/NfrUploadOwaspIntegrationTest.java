package com.artcenter.nfr;

import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.config.CorrelationIdFilter;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NfrUploadOwaspIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ArtworkRepository artworkRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void uploadedArtworkMediaRejectsDisallowedTypesSizesAndUnauthenticatedCallers() throws Exception {
        UserAccount artist = NfrIntegrationSupport.createActiveUser(
                userAccountRepository,
                userRoleRepository,
                passwordEncoder,
                NfrIntegrationSupport.uniqueEmail("nfr-upload"),
                "ARTIST"
        );
        Cookie ownerCookie = NfrIntegrationSupport.accessCookie(mockMvc, artist.getEmail());
        Artwork draft = NfrIntegrationSupport.seedDraft(artworkRepository, artist, "NFR Upload Work");

        MockMultipartFile png = new MockMultipartFile(
                "file", "work.png", "image/png", NfrIntegrationSupport.pngBytes());
        mockMvc.perform(multipart("/api/v1/artworks/" + draft.getId() + "/media").file(png))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(multipart("/api/v1/artworks/" + draft.getId() + "/media")
                        .file(new MockMultipartFile("file", "payload.exe", "application/octet-stream", new byte[]{1, 2, 3}))
                        .cookie(ownerCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MEDIA_TYPE"));

        mockMvc.perform(multipart("/api/v1/artworks/" + draft.getId() + "/media")
                        .file(new MockMultipartFile("file", "fake.png", "image/png", "not-an-image".getBytes()))
                        .cookie(ownerCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MEDIA_CONTENT"));

        byte[] oversized = new byte[10 * 1024 * 1024 + 1];
        mockMvc.perform(multipart("/api/v1/artworks/" + draft.getId() + "/media")
                        .file(new MockMultipartFile("file", "huge.png", "image/png", oversized))
                        .cookie(ownerCookie))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_TOO_LARGE"));

        MvcResult uploaded = mockMvc.perform(multipart("/api/v1/artworks/" + draft.getId() + "/media")
                        .file(png)
                        .cookie(ownerCookie))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(uploaded.getResponse().getContentAsString()).contains("image/png");
    }

    @Test
    void foreignOriginMutationsAndInjectionLikeCredentialsAreRejectedWithoutLeakingSecrets() throws Exception {
        UserAccount buyer = NfrIntegrationSupport.createActiveUser(
                userAccountRepository,
                userRoleRepository,
                passwordEncoder,
                NfrIntegrationSupport.uniqueEmail("nfr-owasp"),
                "BUYER"
        );
        MvcResult login = NfrIntegrationSupport.login(mockMvc, buyer.getEmail());
        Cookie access = login.getResponse().getCookie("artcenter_access");
        Cookie refresh = login.getResponse().getCookie("artcenter_refresh");

        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(access, refresh)
                        .header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(status().isOk());

        MvcResult invalidEmail = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"' OR '1'='1\",\"password\":\"' OR '1'='1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andReturn();
        assertThat(invalidEmail.getResponse().getContentAsString())
                .doesNotContain("SQL", "syntax", "password_hash", NfrIntegrationSupport.PASSWORD);

        MvcResult injectionPassword = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + buyer.getEmail() + "\",\"password\":\"' OR '1'='1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn();
        assertThat(injectionPassword.getResponse().getContentAsString())
                .doesNotContain("SQL", "syntax", "password_hash", NfrIntegrationSupport.PASSWORD);

        MvcResult search = mockMvc.perform(get("/api/v1/discovery/search")
                        .param("q", "'; DROP TABLE users; --")
                        .param("type", "ARTWORKS"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(search.getResponse().getContentAsString())
                .doesNotContain("SQL", "syntax", "DROP TABLE", "password_hash");
        assertThat(userAccountRepository.findById(buyer.getId())).isPresent();
    }

    @Test
    void healthAndErrorResponsesCarryACorrelationIdentifier() throws Exception {
        String correlationId = "nfr-correlation-115";
        mockMvc.perform(get("/api/v1/health").header(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/auth/me").header(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        MvcResult actuatorHealth = mockMvc.perform(get("/actuator/health"))
                .andExpect(jsonPath("$.status").exists())
                .andReturn();
        assertThat(actuatorHealth.getResponse().getStatus()).isIn(200, 503);
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
