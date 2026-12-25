package com.artcenter.admin.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.application.ArtistApplicationReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminApplicationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AdminApplicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ArtistApplicationReviewService reviewService;

    @Test
    @WithMockUser(roles = "BUYER")
    void buyerCannotListAdminApplicationQueue() throws Exception {
        mockMvc.perform(get("/api/v1/admin/applications"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminListsAndDecidesArtistApplication() throws Exception {
        UUID appId = UUID.randomUUID();
        ArtistApplicationResponse sample = new ArtistApplicationResponse(
                appId, UUID.randomUUID(), "APPROVED", "Selam", "Addis Ababa",
                "Painting", "https://selam.art", List.of("https://selam.art/1"),
                "Painter bio", "Approved", Instant.now(), Instant.now()
        );
        when(reviewService.listApplications("PENDING", 0, 20))
                .thenReturn(new PageImpl<>(List.of(sample)));
        when(reviewService.decide(eq(appId), eq("APPROVE"), any()))
                .thenReturn(sample);

        mockMvc.perform(get("/api/v1/admin/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(appId.toString()));

        mockMvc.perform(post("/api/v1/admin/applications/" + appId + "/decision")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"reason\":\"Looks great\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }
}
