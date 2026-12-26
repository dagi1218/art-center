package com.artcenter.sales.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.communication.api.ConversationSummary;
import com.artcenter.sales.application.ArtworkInquiryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ArtworkInquiryController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class ArtworkInquiryControllerTest {

    private static final String URL = "/api/v1/inquiries";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ArtworkInquiryService artworkInquiryService;

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        String request = objectMapper.writeValueAsString(Map.of(
                "artistId", UUID.randomUUID(),
                "message", "I would like to know more about your work."
        ));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verifyNoInteractions(artworkInquiryService);
    }

    @Test
    @WithMockUser(username = "buyer@example.com")
    void generalInquiryWithoutArtworkReturns201() throws Exception {
        UUID conversationId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();

        ConversationSummary response = new ConversationSummary(
                conversationId,
                List.of(buyerId, artistId),
                null,
                "I would like to know more about your work.",
                Instant.now()
        );

        when(artworkInquiryService.submitInquiry(any())).thenReturn(response);

        String request = objectMapper.writeValueAsString(Map.of(
                "artistId", artistId,
                "message", "I would like to know more about your work."
        ));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(conversationId.toString()))
                .andExpect(jsonPath("$.artworkId").doesNotExist())
                .andExpect(jsonPath("$.lastMessagePreview")
                        .value("I would like to know more about your work."));

        verify(artworkInquiryService).submitInquiry(any());
    }

    @Test
    @WithMockUser(username = "buyer@example.com")
    void artworkSpecificInquiryReturns201() throws Exception {
        UUID conversationId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        UUID artworkId = UUID.randomUUID();

        ConversationSummary response = new ConversationSummary(
                conversationId,
                List.of(buyerId, artistId),
                artworkId,
                "I am interested in this artwork.",
                Instant.now()
        );

        when(artworkInquiryService.submitInquiry(any())).thenReturn(response);

        String request = objectMapper.writeValueAsString(Map.of(
                "artistId", artistId,
                "artworkId", artworkId,
                "message", "I am interested in this artwork."
        ));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(conversationId.toString()))
                .andExpect(jsonPath("$.artworkId").value(artworkId.toString()))
                .andExpect(jsonPath("$.lastMessagePreview")
                        .value("I am interested in this artwork."));

        verify(artworkInquiryService).submitInquiry(any());
    }

    @Test
    @WithMockUser(username = "buyer@example.com")
    void missingArtistIdReturns400() throws Exception {
        String request = objectMapper.writeValueAsString(Map.of(
                "message", "I would like to know more about your work."
        ));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(artworkInquiryService);
    }

    @Test
    @WithMockUser(username = "buyer@example.com")
    void shortMessageReturns400() throws Exception {
        String request = objectMapper.writeValueAsString(Map.of(
                "artistId", UUID.randomUUID(),
                "message", "Hi"
        ));

        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(artworkInquiryService);
    }
}
