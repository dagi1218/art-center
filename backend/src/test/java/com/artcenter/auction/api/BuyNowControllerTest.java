
package com.artcenter.auction.api;

import com.artcenter.auction.application.BuyNowService;
import com.artcenter.auction.domain.AuctionOutcome;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.common.idempotency.application.IdempotencyResult;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BuyNowController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class BuyNowControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BuyNowService buyNowService;

    private final UUID auctionId = UUID.randomUUID();
    private final UUID idempotencyKey = UUID.randomUUID();
    private final UUID artworkId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();

    @Test
    void buyNowShouldReturnSuccessfulResponse() throws Exception {
        BigDecimal amount = new BigDecimal("5000.00");
        Instant closedAt = Instant.parse("2026-12-27T10:00:00Z");

        BuyNowResponse response = new BuyNowResponse(
                auctionId,
                artworkId,
                buyerId,
                amount,
                AuctionOutcome.BUY_NOW,
                closedAt,
                false
        );

        when(buyNowService.buyNow(auctionId, idempotencyKey))
                .thenReturn(new IdempotencyResult<>(200, response, false));

        mockMvc.perform(post(
                        "/api/v1/auctions/{auctionId}/buy-now",
                        auctionId
                )
                        .header("Idempotency-Key", idempotencyKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auctionId").value(auctionId.toString()))
                .andExpect(jsonPath("$.artworkId").value(artworkId.toString()))
                .andExpect(jsonPath("$.buyerId").value(buyerId.toString()))
                .andExpect(jsonPath("$.amount").value(5000.00))
                .andExpect(jsonPath("$.outcome").value("BUY_NOW"))
                .andExpect(jsonPath("$.closedAt").exists())
                .andExpect(jsonPath("$.replayed").value(false));

        verify(buyNowService).buyNow(auctionId, idempotencyKey);
    }

    @Test
    void buyNowShouldRejectMissingIdempotencyKey() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/auctions/{auctionId}/buy-now",
                        auctionId
                ))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("MISSING_REQUIRED_HEADER"));

        verifyNoInteractions(buyNowService);
    }

    @Test
    void buyNowShouldReturnConflictWhenAuctionIsUnavailable()
            throws Exception {

        when(buyNowService.buyNow(auctionId, idempotencyKey))
                .thenThrow(new DomainException(
                        HttpStatus.CONFLICT,
                        "AUCTION_NOT_AVAILABLE_FOR_BUY_NOW",
                        "Buy-now is only available for scheduled or active auctions."
                ));

        mockMvc.perform(post(
                        "/api/v1/auctions/{auctionId}/buy-now",
                        auctionId
                )
                        .header("Idempotency-Key", idempotencyKey))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("AUCTION_NOT_AVAILABLE_FOR_BUY_NOW"));

        verify(buyNowService).buyNow(auctionId, idempotencyKey);
    }

    @Test
    void buyNowShouldReturnReplayedResponse() throws Exception {
        BuyNowResponse response = new BuyNowResponse(
                auctionId,
                artworkId,
                buyerId,
                new BigDecimal("5000.00"),
                AuctionOutcome.BUY_NOW,
                Instant.parse("2026-12-27T10:00:00Z"),
                true
        );

        when(buyNowService.buyNow(auctionId, idempotencyKey))
                .thenReturn(new IdempotencyResult<>(200, response, true));

        mockMvc.perform(post(
                        "/api/v1/auctions/{auctionId}/buy-now",
                        auctionId
                )
                        .header("Idempotency-Key", idempotencyKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("BUY_NOW"))
                .andExpect(jsonPath("$.replayed").value(true));

        verify(buyNowService).buyNow(auctionId, idempotencyKey);
    }
}
