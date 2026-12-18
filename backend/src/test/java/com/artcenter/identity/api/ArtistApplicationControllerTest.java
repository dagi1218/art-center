package com.artcenter.identity.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.application.ArtistApplicationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ArtistApplicationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class ArtistApplicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ArtistApplicationService applicationService;

    private static final String VALID_JSON = """
            {
              "displayName": "Selamawit Tadesse",
              "location": "Addis Ababa, Ethiopia",
              "primaryMedium": "Painting",
              "websiteUrl": "https://instagram.com/selamawit.studio",
              "statement": "I paint the city at the edges of the day when Addis light is quiet and honest.",
              "portfolioUrls": ["https://portfolio.example.com/work-1"],
              "declarationsConfirmed": true
            }
            """;

    @Test
    void unauthenticatedPostReturns401ApiError() throws Exception {
        mockMvc.perform(post("/api/v1/onboarding/artist/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void authenticatedSubmitReturns201CreatedWithPendingStatus() throws Exception {
        UUID appId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(applicationService.submitApplication(any())).thenReturn(new ArtistApplicationResponse(
                appId,
                userId,
                "PENDING",
                "Selamawit Tadesse",
                "Addis Ababa, Ethiopia",
                "Painting",
                "https://instagram.com/selamawit.studio",
                List.of("https://portfolio.example.com/work-1"),
                "I paint the city at the edges of the day when Addis light is quiet and honest.",
                null,
                Instant.now(),
                null
        ));

        mockMvc.perform(post("/api/v1/onboarding/artist/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(appId.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.primaryMedium").value("Painting"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void invalidPayloadReturns400WithFieldErrors() throws Exception {
        String invalidJson = """
                {
                  "displayName": "A",
                  "primaryMedium": "",
                  "statement": "Too short",
                  "portfolioUrls": [],
                  "declarationsConfirmed": false
                }
                """;

        mockMvc.perform(post("/api/v1/onboarding/artist/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.displayName").exists())
                .andExpect(jsonPath("$.fieldErrors.primaryMedium").exists())
                .andExpect(jsonPath("$.fieldErrors.statement").exists())
                .andExpect(jsonPath("$.fieldErrors.portfolioUrls").exists())
                .andExpect(jsonPath("$.fieldErrors.declarationsConfirmed").exists());
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void domainConflictMapsTo409ApiError() throws Exception {
        when(applicationService.submitApplication(any())).thenThrow(new DomainException(
                HttpStatus.CONFLICT,
                "DUPLICATE_PENDING_APPLICATION",
                "You already have a pending artist application under review."
        ));

        mockMvc.perform(post("/api/v1/onboarding/artist/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PENDING_APPLICATION"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void getMyApplicationReturns404WhenAbsent() throws Exception {
        when(applicationService.getMyApplication()).thenThrow(new DomainException(
                HttpStatus.NOT_FOUND,
                "APPLICATION_NOT_FOUND",
                "No artist application has been submitted for this account yet."
        ));

        mockMvc.perform(get("/api/v1/onboarding/artist/application"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
    }
}
