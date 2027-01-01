package com.artcenter.sales.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.sales.application.CommissionService;
import com.artcenter.sales.domain.CommissionStatus;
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
import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CommissionController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class CommissionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CommissionService commissionService;

    @Test
    void unauthenticatedCallerGets401() throws Exception {
        mockMvc.perform(post("/api/v1/commissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "artistId": "%s",
                                  "brief": "A custom oil portrait of Addis Ababa at dusk.",
                                  "budgetEtb": 12000
                                }
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "BUYER")
    void buyerCanCreateCommissionRequestAndGets201() throws Exception {
        UUID commissionId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID artistId = UUID.randomUUID();
        when(commissionService.createCommission(any())).thenReturn(new CommissionResponse(
                commissionId,
                buyerId,
                artistId,
                "A custom oil portrait of Addis Ababa at dusk.",
                new BigDecimal("12000.00"),
                LocalDate.now().plusDays(30),
                CommissionStatus.REQUESTED,
                null,
                Instant.now(),
                Instant.now()
        ));

        mockMvc.perform(post("/api/v1/commissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "artistId": "%s",
                                  "brief": "A custom oil portrait of Addis Ababa at dusk.",
                                  "budgetEtb": 12000.00
                                }
                                """.formatted(artistId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(commissionId.toString()))
                .andExpect(jsonPath("$.status").value("REQUESTED"));
    }

    @Test
    @WithMockUser(roles = "BUYER")
    void invalidPayloadReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/commissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "artistId": "%s",
                                  "brief": "Too short",
                                  "budgetEtb": 50
                                }
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "BUYER")
    void buyerCanListOwnCommissions() throws Exception {
        UUID commissionId = UUID.randomUUID();
        when(commissionService.listMyCommissions()).thenReturn(java.util.List.of(new CommissionResponse(
                commissionId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Custom sculpture commission.",
                new BigDecimal("25000.00"),
                LocalDate.now().plusDays(45),
                CommissionStatus.REQUESTED,
                null,
                Instant.now(),
                Instant.now()
        )));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/commissions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(commissionId.toString()));
    }
}
