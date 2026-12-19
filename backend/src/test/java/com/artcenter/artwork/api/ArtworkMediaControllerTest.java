package com.artcenter.artwork.api;

import com.artcenter.artwork.application.ArtworkMediaService;
import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ArtworkMediaController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class ArtworkMediaControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ArtworkMediaService artworkMediaService;

    private static final UUID ARTWORK_ID = UUID.randomUUID();
    private static final UUID ASSET_ID = UUID.randomUUID();

    private static MockMultipartFile png() {
        return new MockMultipartFile("file", "a.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 1});
    }

    @Test
    void unauthenticatedUploadReturns401() throws Exception {
        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", ARTWORK_ID).file(png()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(artworkMediaService);
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void validUploadReturns201WithAsset() throws Exception {
        MediaAssetResponse resp = new MediaAssetResponse(ASSET_ID,
                "/api/v1/artworks/" + ARTWORK_ID + "/media/" + ASSET_ID, "image/png", 5L);
        when(artworkMediaService.upload(eq(ARTWORK_ID), any())).thenReturn(resp);

        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", ARTWORK_ID).file(png()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(ASSET_ID.toString()))
                .andExpect(jsonPath("$.mimeType").value("image/png"))
                .andExpect(jsonPath("$.sizeBytes").value(5));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void invalidMediaMapsTo400WithCode() throws Exception {
        when(artworkMediaService.upload(eq(ARTWORK_ID), any())).thenThrow(new DomainException(
                HttpStatus.BAD_REQUEST, "INVALID_MEDIA_TYPE", "Only JPEG, PNG and WebP images are supported."));

        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", ARTWORK_ID).file(png()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MEDIA_TYPE"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void tooLargeMediaMapsTo400WithCode() throws Exception {
        when(artworkMediaService.upload(eq(ARTWORK_ID), any())).thenThrow(new DomainException(
                HttpStatus.BAD_REQUEST, "MEDIA_TOO_LARGE", "too big"));

        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", ARTWORK_ID).file(png()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_TOO_LARGE"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void providerFailureMapsTo502() throws Exception {
        when(artworkMediaService.upload(eq(ARTWORK_ID), any())).thenThrow(new DomainException(
                HttpStatus.BAD_GATEWAY, "MEDIA_UPLOAD_FAILED", "provider down"));

        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", ARTWORK_ID).file(png()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("MEDIA_UPLOAD_FAILED"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void nonOwnerUploadMapsTo403() throws Exception {
        when(artworkMediaService.upload(eq(ARTWORK_ID), any())).thenThrow(new DomainException(
                HttpStatus.FORBIDDEN, "ARTWORK_NOT_OWNED", "not yours"));

        mockMvc.perform(multipart("/api/v1/artworks/{id}/media", ARTWORK_ID).file(png()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTWORK_NOT_OWNED"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void downloadReturnsBytesWithContentType() throws Exception {
        byte[] bytes = new byte[]{(byte) 0x89, 'P', 'N', 'G'};
        when(artworkMediaService.download(ARTWORK_ID, ASSET_ID))
                .thenReturn(new ArtworkMediaService.DownloadedMedia(bytes, "image/png"));

        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", ARTWORK_ID, ASSET_ID))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"));
    }

    @Test
    @WithMockUser(username = "artist@example.com")
    void downloadMissingAssetMapsTo404() throws Exception {
        when(artworkMediaService.download(ARTWORK_ID, ASSET_ID)).thenThrow(new DomainException(
                HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "missing"));

        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", ARTWORK_ID, ASSET_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEDIA_NOT_FOUND"));
    }

    @Test
    void unauthenticatedDownloadOfPrivateAssetReturns401() throws Exception {
        when(artworkMediaService.download(ARTWORK_ID, ASSET_ID)).thenThrow(new DomainException(
                HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "no auth"));

        mockMvc.perform(get("/api/v1/artworks/{id}/media/{assetId}", ARTWORK_ID, ASSET_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}