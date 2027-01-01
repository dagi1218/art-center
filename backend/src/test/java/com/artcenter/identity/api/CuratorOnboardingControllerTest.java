package com.artcenter.identity.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.application.CuratorOnboardingService;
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
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CuratorOnboardingController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class CuratorOnboardingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CuratorOnboardingService curatorService;

    @Test
    @WithMockUser(roles = "BUYER")
    void buyerCanApplyForCuratorAndGets201() throws Exception {
        UUID appId = UUID.randomUUID();
        when(curatorService.submitApplication(any())).thenReturn(new CuratorApplicationResponse(
                appId, UUID.randomUUID(), "PENDING",
                "Experienced curator focusing on East African visual art.",
                "Addis Museum", List.of(), null, null, Instant.now(), null
        ));

        mockMvc.perform(post("/api/v1/onboarding/curator/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"curatorialBio":"Experienced curator focusing on East African visual art.","affiliatedInstitution":"Addis Museum"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @WithMockUser(roles = "BUYER")
    void buyerCannotIssueCuratorInvitation() throws Exception {
        mockMvc.perform(post("/api/v1/onboarding/curator/invitations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteeEmail\":\"curator@example.com\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanIssueCuratorInvitation() throws Exception {
        UUID invId = UUID.randomUUID();
        when(curatorService.issueInvitation(any())).thenReturn(new CuratorInvitationResponse(
                invId, "tok-123", "curator@example.com", UUID.randomUUID(),
                "Welcome", "ISSUED", Instant.now().plusSeconds(3600), null, Instant.now()
        ));

        mockMvc.perform(post("/api/v1/onboarding/curator/invitations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteeEmail\":\"curator@example.com\",\"note\":\"Welcome\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ISSUED"));
    }
}
