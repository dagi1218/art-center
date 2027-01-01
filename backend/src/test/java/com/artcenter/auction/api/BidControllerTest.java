
package com.artcenter.auction.api;

import com.artcenter.auction.application.BidService;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.common.idempotency.application.IdempotencyResult;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BidController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class BidControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BidService bidService;

    private final UUID auctionId = UUID.randomUUID();
    private final UUID idempotencyKey = UUID.randomUUID();

    @Test
    void placeBidShouldReturnCreatedResponse() throws Exception {
        UUID bidId = UUID.randomUUID();

        BidResponse response = new BidResponse(
                bidId,
                auctionId,
                new BigDecimal("1000.00"),
                Instant.parse("2026-12-25T10:00:00Z"),
                false
        );

        when(bidService.placeBid(
                eq(auctionId),
                any(PlaceBidRequest.class),
                eq(idempotencyKey)
        )).thenReturn(new IdempotencyResult<>(201, response, false));

        mockMvc.perform(post("/api/v1/auctions/{auctionId}/bids", auctionId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "amount": 1000.00
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(bidId.toString()))
                .andExpect(jsonPath("$.auctionId").value(auctionId.toString()))
                .andExpect(jsonPath("$.amount").value(1000.00))
                .andExpect(jsonPath("$.replayed").value(false));

        verify(bidService).placeBid(
                eq(auctionId),
                any(PlaceBidRequest.class),
                eq(idempotencyKey)
        );
    }

    @Test
    void placeBidShouldRejectZeroAmount() throws Exception {
        mockMvc.perform(post("/api/v1/auctions/{auctionId}/bids", auctionId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "amount": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(bidService);
    }

    @Test
    void placeBidShouldRejectMissingAmount() throws Exception {
        mockMvc.perform(post("/api/v1/auctions/{auctionId}/bids", auctionId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(bidService);
    }

    @Test
    void placeBidShouldRejectAmountWithMoreThanTwoDecimalPlaces()
            throws Exception {
        mockMvc.perform(post("/api/v1/auctions/{auctionId}/bids", auctionId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "amount": 1000.123
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(bidService);
    }

    @Test
    void placeBidShouldRejectMalformedJson() throws Exception {
        mockMvc.perform(post("/api/v1/auctions/{auctionId}/bids", auctionId)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ invalid json }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));

        verifyNoInteractions(bidService);
    }

    @Test
    void getBidHistoryShouldReturnPublicBidDataWithoutBidderIdentity()
            throws Exception {
        UUID bidId = UUID.randomUUID();

        when(bidService.getPublicBidHistory(auctionId))
                .thenReturn(List.of(
                        new PublicBidResponse(
                                bidId,
                                new BigDecimal("1000.00"),
                                Instant.parse("2026-12-25T10:00:00Z"),
                                BidStatus.ACTIVE
                        )
                ));

        mockMvc.perform(get("/api/v1/auctions/{auctionId}/bids", auctionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(bidId.toString()))
                .andExpect(jsonPath("$[0].amount").value(1000.00))
                .andExpect(jsonPath("$[0].createdAt").exists())
                .andExpect(jsonPath("$[0].bidderId").doesNotExist())
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));

        verify(bidService).getPublicBidHistory(auctionId);
    }

    @Test
    void placeBidShouldRejectMissingIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/v1/auctions/{auctionId}/bids", auctionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "amount": 1000
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("MISSING_REQUIRED_HEADER"));

        verifyNoInteractions(bidService);
    }

    @Test
    void withdrawBidShouldReturnNoContent() throws Exception {
        UUID bidId = UUID.randomUUID();

        mockMvc.perform(delete(
                        "/api/v1/auctions/{auctionId}/bids/{bidId}",
                        auctionId,
                        bidId
                ))
                .andExpect(status().isNoContent());

        verify(bidService).withdrawBid(auctionId, bidId);
        }
}
