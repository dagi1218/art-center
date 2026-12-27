package com.artcenter.identity.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.application.ArtistProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ArtistProfileController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class ArtistProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ArtistProfileService profileService;

    private ArtistPublicProfileResponse sampleResponse(UUID artistId, boolean openForCommissions) {
        return new ArtistPublicProfileResponse(
                artistId,
                "Selamawit Bekele",
                "Oil & Mixed-Media Painter",
                "Oil on Linen",
                "Addis Ababa visual artist.",
                "Addis Ababa",
                "https://selam.art",
                List.of("https://instagram.com/selam"),
                List.of("https://selam.art/work1"),
                true,
                List.of(new ProfessionalCredentialBadgeResponse("ARTIST","Verified Artist","APPROVED",ProfessionalCredentialBadgeResponse.SCOPE)),
                openForCommissions,
                openForCommissions ? new BigDecimal("18000") : null,
                openForCommissions ? "Informational starting rates." : null,
                openForCommissions
                        ? List.of(new CommissionRateDto(
                        "Custom Portrait",
                        new BigDecimal("18000"),
                        "per canvas",
                        "3-4 weeks",
                        "Final quote agreed via negotiation."
                ))
                        : List.of(),
                ArtistPublicProfileResponse.RATES_DISCLAIMER,
                "PUBLIC",
                null,
                Instant.now()
        );
    }

    @Test
    void anonymousCallerCanViewPublicArtistProfileWithoutPrivateContactFields() throws Exception {
        UUID artistId = UUID.randomUUID();
        when(profileService.getPublicProfile(artistId)).thenReturn(sampleResponse(artistId, true));

        mockMvc.perform(get("/api/v1/artists/{artistId}", artistId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Selamawit Bekele"))
                .andExpect(jsonPath("$.verifiedArtist").value(true))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phoneNumber").doesNotExist())
                .andExpect(jsonPath("$.commissionRates[0].category").value("Custom Portrait"));
    }

    @Test
    @WithMockUser(roles = "BUYER")
    void buyerCannotPatchArtistProfile() throws Exception {
        mockMvc.perform(patch("/api/v1/artists/me/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bio\":\"Unauthorized update attempt\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ARTIST")
    void artistCanUpdateProfileAndCommissionRates() throws Exception {
        UUID artistId = UUID.randomUUID();
        when(profileService.updateMyProfile(any())).thenReturn(sampleResponse(artistId, true));

        mockMvc.perform(patch("/api/v1/artists/me/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName": "Selamawit Bekele",
                                  "openForCommissions": true,
                                  "startingCommissionEtb": 18000
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openForCommissions").value(true))
                .andExpect(jsonPath("$.startingCommissionEtb").value(18000));
    }

    @Test
    @WithMockUser(roles = "ARTIST")
    void artistCanClearCommissionRates() throws Exception {
        UUID artistId = UUID.randomUUID();
        when(profileService.clearMyCommissionRates()).thenReturn(sampleResponse(artistId, false));

        mockMvc.perform(delete("/api/v1/artists/me/commission-rates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openForCommissions").value(false))
                .andExpect(jsonPath("$.commissionRates").isEmpty());
    }
}
