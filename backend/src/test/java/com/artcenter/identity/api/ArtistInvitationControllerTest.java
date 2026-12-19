package com.artcenter.identity.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.application.ArtistInvitationService;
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
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ArtistInvitationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class ArtistInvitationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ArtistInvitationService invitationService;

    private ArtistInvitationResponse sampleResponse(String status, Instant acceptedAt) {
        Instant now = Instant.now();
        return new ArtistInvitationResponse(
                UUID.randomUUID(),
                "secure-token-value-12345",
                "invited@studio.et",
                UUID.randomUUID(),
                "We loved your textile series at the Addis show.",
                status,
                now.plus(14, ChronoUnit.DAYS),
                acceptedAt,
                now
        );
    }

    @Test
    void unauthenticatedIssueReturns401() throws Exception {
        mockMvc.perform(post("/api/v1/onboarding/artist/invitations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteeEmail\":\"invited@studio.et\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    @WithMockUser(username = "buyer@example.com")
    void buyerCannotIssueInvitation403() throws Exception {
        when(invitationService.issueInvitation(any())).thenThrow(new DomainException(
                HttpStatus.FORBIDDEN,
                "INSUFFICIENT_ROLE",
                "Only administrators or authorized curators can issue artist invitations."
        ));

        mockMvc.perform(post("/api/v1/onboarding/artist/invitations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteeEmail\":\"invited@studio.et\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_ROLE"));
    }

    @Test
    @WithMockUser(username = "curator@example.com")
    void curatorIssueReturns201Created() throws Exception {
        when(invitationService.issueInvitation(any())).thenReturn(sampleResponse("ISSUED", null));

        mockMvc.perform(post("/api/v1/onboarding/artist/invitations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteeEmail\":\"invited@studio.et\",\"note\":\"Welcome\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.inviteeEmail").value("invited@studio.et"));
    }

    @Test
    @WithMockUser(username = "curator@example.com")
    void invalidInviteeEmailReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/onboarding/artist/invitations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteeEmail\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.inviteeEmail").exists());
    }

    @Test
    @WithMockUser(username = "invited@studio.et")
    void acceptValidTokenReturns200() throws Exception {
        when(invitationService.acceptInvitation("secure-token-value-12345"))
                .thenReturn(sampleResponse("ACCEPTED", Instant.now()));

        mockMvc.perform(post("/api/v1/onboarding/artist/invitations/secure-token-value-12345/accept"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    @WithMockUser(username = "curator@example.com")
    void listInvitationsReturnsArray() throws Exception {
        when(invitationService.listInvitations()).thenReturn(List.of(sampleResponse("ISSUED", null)));

        mockMvc.perform(get("/api/v1/onboarding/artist/invitations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].inviteeEmail").value("invited@studio.et"));
    }
}
