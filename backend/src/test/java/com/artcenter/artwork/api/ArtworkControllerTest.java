package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkService;
import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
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
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ArtworkController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class ArtworkControllerTest {

    private static final String URL = "/api/v1/artworks";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ArtworkService artworkService;

    private static Map<String, Object> validBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", "Addis Dusk Study");
        body.put("medium", "Oil on Linen");
        body.put("dimensions", "90 x 120 cm");
        body.put("year", 2025);
        body.put("priceEtb", 48000);
        body.put("category", "Painting");
        body.put("description", "A study of dusk light.");
        body.put("imageUrl", "/images/artworks/art-01.jpg");
        body.put("authenticityConfirmed", false);
        body.put("creationDate", "2025-03-01");
        body.put("tags", List.of("abstract", "dusk"));
        return body;
    }

    private static List<String> tags(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> "tag" + i).toList();
    }

    private String json(Map<String, Object> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    private ArtworkResponse sampleResponse() {
        return new ArtworkResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Selamawit Tadesse",
                "Addis Dusk Study",
                "/images/artworks/art-01.jpg",
                "Oil on Linen",
                "90 x 120 cm",
                2025,
                new BigDecimal("48000"),
                "Available",
                "Painting",
                "A study of dusk light.",
                LocalDate.of(2025, 3, 1),
                List.of("abstract", "dusk"),
                "DRAFT",
                "PRIVATE",
                false,
                Instant.now(),
                Instant.now()
        );
    }

    static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of("title", null, "title"),
                Arguments.of("title", "", "title"),
                Arguments.of("title", "x".repeat(161), "title"),
                Arguments.of("medium", null, "medium"),
                Arguments.of("medium", "", "medium"),
                Arguments.of("medium", "x".repeat(81), "medium"),
                Arguments.of("dimensions", null, "dimensions"),
                Arguments.of("dimensions", "x".repeat(81), "dimensions"),
                Arguments.of("year", null, "year"),
                Arguments.of("year", 1899, "year"),
                Arguments.of("year", 2101, "year"),
                Arguments.of("priceEtb", null, "priceEtb"),
                Arguments.of("priceEtb", 0, "priceEtb"),
                Arguments.of("priceEtb", 0.99, "priceEtb"),
                Arguments.of("priceEtb", 12.345, "priceEtb"),
                Arguments.of("category", "x".repeat(81), "category"),
                Arguments.of("description", "x".repeat(2501), "description"),
                Arguments.of("imageUrl", "ftp://example.com/a.jpg", "imageUrl"),
                Arguments.of("imageUrl", "images/a.jpg", "imageUrl"),
                Arguments.of("imageUrl", "/" + "x".repeat(500), "imageUrl"),
                Arguments.of("creationDate", "2999-01-01", "creationDate"),
                Arguments.of("tags", tags(11), "tags"),
                Arguments.of("tags", List.of(""), "tags[0]"),
                Arguments.of("tags", List.of("x".repeat(41)), "tags[0]")
                
        );
    }

    static Stream<Arguments> validBoundaryFields() {
        return Stream.of(
                Arguments.of("title", "x".repeat(160)),
                Arguments.of("year", 1900),
                Arguments.of("year", 2100),
                Arguments.of("priceEtb", 1),
                Arguments.of("priceEtb", 48000.50),
                Arguments.of("category", "x".repeat(80)),
                Arguments.of("description", "x".repeat(2500)),
                Arguments.of("imageUrl", "https://example.com/a.jpg"),
                Arguments.of("imageUrl", "/images/artworks/art-02.jpg"),
                Arguments.of("tags", tags(10)),
                Arguments.of("tags", List.of("x".repeat(40))),
                Arguments.of("authenticityConfirmed", true),
                Arguments.of("imageUrl", "http://example.com/a.jpg")
        );
    }

    @Test
    void unauthenticatedPostReturns401ApiError() throws Exception {
        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validBody())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(artworkService);
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void validRequestReturns201WithDraftArtwork() throws Exception {
        ArtworkResponse response = sampleResponse();
        when(artworkService.createDraft(any())).thenReturn(response);

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validBody())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(response.id().toString()))
                .andExpect(jsonPath("$.lifecycleState").value("DRAFT"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.year").value(2025))
                .andExpect(jsonPath("$.status").value("Available"))
                .andExpect(jsonPath("$.creationDate").value("2025-03-01"))
                .andExpect(jsonPath("$.tags[0]").value("abstract"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void requestBodyIsPassedToServiceWithAllFields() throws Exception {
        when(artworkService.createDraft(any())).thenReturn(sampleResponse());

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validBody())))
                .andExpect(status().isCreated());

        ArgumentCaptor<CreateArtworkRequest> captor = ArgumentCaptor.forClass(CreateArtworkRequest.class);
        verify(artworkService).createDraft(captor.capture());
        CreateArtworkRequest sent = captor.getValue();
        assertThat(sent.title()).isEqualTo("Addis Dusk Study");
        assertThat(sent.medium()).isEqualTo("Oil on Linen");
        assertThat(sent.dimensions()).isEqualTo("90 x 120 cm");
        assertThat(sent.year()).isEqualTo(2025);
        assertThat(sent.priceEtb()).isEqualByComparingTo("48000");
        assertThat(sent.category()).isEqualTo("Painting");
        assertThat(sent.imageUrl()).isEqualTo("/images/artworks/art-01.jpg");
        assertThat(sent.creationDate()).isEqualTo(LocalDate.of(2025, 3, 1));
        assertThat(sent.tags()).containsExactly("abstract", "dusk");
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void requestWithOnlyRequiredFieldsReturns201() throws Exception {
        when(artworkService.createDraft(any())).thenReturn(sampleResponse());
        Map<String, Object> minimal = new LinkedHashMap<>();
        minimal.put("title", "Addis Dusk Study");
        minimal.put("medium", "Oil on Linen");
        minimal.put("dimensions", "90 x 120 cm");
        minimal.put("year", 2025);
        minimal.put("priceEtb", 48000);

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(minimal)))
                .andExpect(status().isCreated());

        ArgumentCaptor<CreateArtworkRequest> captor = ArgumentCaptor.forClass(CreateArtworkRequest.class);
        verify(artworkService).createDraft(captor.capture());
        CreateArtworkRequest sent = captor.getValue();
        assertThat(sent.category()).isNull();
        assertThat(sent.imageUrl()).isNull();
        assertThat(sent.creationDate()).isNull();
        assertThat(sent.tags()).isNull();
        assertThat(sent.authenticityConfirmed()).isNull();
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void ownerAndStateFieldsInBodyAreIgnored() throws Exception {
        when(artworkService.createDraft(any())).thenReturn(sampleResponse());
        Map<String, Object> body = validBody();
        body.put("artistId", UUID.randomUUID().toString());
        body.put("ownerId", UUID.randomUUID().toString());
        body.put("lifecycleState", "PUBLISHED");
        body.put("visibility", "PUBLIC");

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void invalidPayloadReturns400WithFieldErrors() throws Exception {
        String invalidJson = """
                {
                  "medium": "",
                  "year": 1850,
                  "priceEtb": 0,
                  "imageUrl": "ftp://example.com/a.jpg",
                  "creationDate": "2999-01-01",
                  "tags": ["a","b","c","d","e","f","g","h","i","j","k"]
                }
                """;

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.medium").exists())
                .andExpect(jsonPath("$.fieldErrors.dimensions").exists())
                .andExpect(jsonPath("$.fieldErrors.year").exists())
                .andExpect(jsonPath("$.fieldErrors.priceEtb").exists())
                .andExpect(jsonPath("$.fieldErrors.imageUrl").exists())
                .andExpect(jsonPath("$.fieldErrors.creationDate").exists())
                .andExpect(jsonPath("$.fieldErrors.tags").exists());

        verifyNoInteractions(artworkService);
    }

    @ParameterizedTest(name = "[{index}] rejects invalid {0}")
    @MethodSource("invalidFields")
    @WithMockUser(username = "artist@example.com")
    void invalidFieldReturns400WithFieldError(String field, Object badValue, String errorPath)
            throws Exception {
        Map<String, Object> body = validBody();
        body.put(field, badValue);

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors['" + errorPath + "']").exists());

        verifyNoInteractions(artworkService);
    }

    @ParameterizedTest(name = "[{index}] accepts boundary {0}")
    @MethodSource("validBoundaryFields")
    @WithMockUser(username = "artist@example.com")
    void boundaryValueIsAccepted(String field, Object value) throws Exception {
        when(artworkService.createDraft(any())).thenReturn(sampleResponse());
        Map<String, Object> body = validBody();
        body.put(field, value);

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void malformedJsonReturns400() throws Exception {
        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));

        verifyNoInteractions(artworkService);
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void creationDateInWrongFormatReturns400() throws Exception {
        Map<String, Object> body = validBody();
        body.put("creationDate", "01/03/2025");

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));

        verifyNoInteractions(artworkService);
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void missingBodyReturns400() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));

        verifyNoInteractions(artworkService);
    }

    @Test
    @WithMockUser(username = "buyer@example.com")
    void nonArtistMapsTo403ApiError() throws Exception {
        when(artworkService.createDraft(any())).thenThrow(new DomainException(
                HttpStatus.FORBIDDEN,
                "ARTIST_APPROVAL_REQUIRED",
                "Only approved artists can create artworks."
        ));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validBody())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTIST_APPROVAL_REQUIRED"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void dateOutsideYearMapsTo400ApiError() throws Exception {
        when(artworkService.createDraft(any())).thenThrow(new DomainException(
                HttpStatus.BAD_REQUEST,
                "INVALID_ARTWORK_DATE",
                "Creation date must fall within the given year."
        ));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validBody())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ARTWORK_DATE"));
    }

    @Test
    @WithMockUser(username = "ghost@example.com")
    void unresolvedAccountMapsTo401ApiError() throws Exception {
        when(artworkService.createDraft(any())).thenThrow(new DomainException(
                HttpStatus.UNAUTHORIZED,
                "ACCOUNT_NOT_FOUND",
                "Authenticated account could not be resolved."
        ));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validBody())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }
}