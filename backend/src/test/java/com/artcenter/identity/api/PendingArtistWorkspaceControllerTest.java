package com.artcenter.identity.api;

import com.artcenter.artwork.application.ArtworkDraftView;
import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.application.PendingArtistWorkspaceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PendingArtistWorkspaceController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class PendingArtistWorkspaceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PendingArtistWorkspaceService workspaceService;

    private static final String VALID_DRAFT_JSON = """
            {
              "title": "Addis Dusk Study",
              "medium": "Oil on Linen",
              "dimensions": "90 x 120 cm",
              "year": 2026,
              "priceEtb": 48000,
              "category": "Painting",
              "description": "Evening study in warm ochres.",
              "imageUrl": "/images/artworks/art-01.jpg",
              "authenticityConfirmed": true
            }
            """;

    private ArtistApplicationResponse sampleApp(UUID applicantId) {
        return new ArtistApplicationResponse(
                UUID.randomUUID(),
                applicantId,
                "PENDING",
                "Selamawit Tadesse",
                "Addis Ababa, Ethiopia",
                "Painting",
                "https://studio.example.com",
                List.of("https://portfolio.example.com/work-1"),
                "Ethiopian painter working with layered mineral pigments and handmade linen.",
                null,
                Instant.now(),
                null
        );
    }

    private ArtworkDraftView sampleDraft(UUID applicantId, UUID draftId) {
        return new ArtworkDraftView(
                draftId,
                "Addis Dusk Study",
                applicantId,
                "Selamawit Tadesse",
                "/images/artworks/art-01.jpg",
                "Oil on Linen",
                "90 x 120 cm",
                2026,
                new BigDecimal("48000"),
                "Available",
                "Painting",
                "Evening study in warm ochres.",
                "DRAFT",
                "PRIVATE",
                true,
                Instant.now(),
                Instant.now()
        );
    }

    @Test
    void unauthenticatedWorkspaceGetReturns401ApiError() throws Exception {
        mockMvc.perform(get("/api/v1/onboarding/artist/workspace"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void authenticatedPendingApplicantGetsWorkspace200() throws Exception {
        UUID applicantId = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();
        when(workspaceService.getMyWorkspace()).thenReturn(new PendingArtistWorkspaceResponse(
                sampleApp(applicantId),
                List.of(sampleDraft(applicantId, draftId)),
                false,
                false
        ));

        mockMvc.perform(get("/api/v1/onboarding/artist/workspace"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishingAllowed").value(false))
                .andExpect(jsonPath("$.application.status").value("PENDING"))
                .andExpect(jsonPath("$.privateDrafts[0].lifecycleState").value("DRAFT"))
                .andExpect(jsonPath("$.privateDrafts[0].visibility").value("PRIVATE"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void authenticatedPendingApplicantUpdatesDossier200() throws Exception {
        UUID applicantId = UUID.randomUUID();
        when(workspaceService.updatePendingApplication(any())).thenReturn(sampleApp(applicantId));

        String validPatch = """
                {
                  "displayName": "Selamawit Tadesse",
                  "location": "Addis Ababa, Ethiopia",
                  "primaryMedium": "Painting",
                  "websiteUrl": "https://studio.example.com",
                  "statement": "Ethiopian painter working with layered mineral pigments and handmade linen.",
                  "portfolioUrls": ["https://portfolio.example.com/work-1"]
                }
                """;

        mockMvc.perform(patch("/api/v1/onboarding/artist/application")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPatch))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void authenticatedPendingApplicantCreatesUpdatesAndDeletesDraft() throws Exception {
        UUID applicantId = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();
        ArtworkDraftView view = sampleDraft(applicantId, draftId);
        when(workspaceService.createPrivateDraft(any())).thenReturn(view);
        when(workspaceService.updatePrivateDraft(eq(draftId), any())).thenReturn(view);
        doNothing().when(workspaceService).deletePrivateDraft(draftId);

        mockMvc.perform(post("/api/v1/onboarding/artist/workspace/drafts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DRAFT_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(draftId.toString()))
                .andExpect(jsonPath("$.lifecycleState").value("DRAFT"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"));

        mockMvc.perform(patch("/api/v1/onboarding/artist/workspace/drafts/" + draftId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_DRAFT_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(draftId.toString()));

        mockMvc.perform(delete("/api/v1/onboarding/artist/workspace/drafts/" + draftId))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void invalidDraftPayloadReturns400WithFieldErrors() throws Exception {
        String invalidJson = """
                {
                  "title": "",
                  "medium": "",
                  "dimensions": "",
                  "year": 1800,
                  "priceEtb": 0
                }
                """;

        mockMvc.perform(post("/api/v1/onboarding/artist/workspace/drafts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.priceEtb").exists());
    }

    @Test
    @WithMockUser(username = "nonadmin@example.com")
    void forbiddenWorkspaceLookupReturns403ApiError() throws Exception {
        UUID otherApplicantId = UUID.randomUUID();
        when(workspaceService.getWorkspaceForApplicant(otherApplicantId))
                .thenThrow(new DomainException(
                        HttpStatus.FORBIDDEN,
                        "WORKSPACE_FORBIDDEN",
                        "You do not have permission to view another applicant's pending workspace."
                ));

        mockMvc.perform(get("/api/v1/onboarding/artist/workspace/" + otherApplicantId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("WORKSPACE_FORBIDDEN"));
    }
}
