package com.artcenter.auction.api;

import com.artcenter.auction.application.BuyNowService;
import com.artcenter.common.idempotency.application.IdempotencyResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auctions/{auctionId}/buy-now")
public class BuyNowController {

    private final BuyNowService buyNowService;

    public BuyNowController(BuyNowService buyNowService) {
        this.buyNowService = buyNowService;
    }

    @PostMapping
    public ResponseEntity<BuyNowResponse> buyNow(
            @PathVariable UUID auctionId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey
    ) {
        IdempotencyResult<BuyNowResponse> result =
                buyNowService.buyNow(auctionId, idempotencyKey);

        return ResponseEntity
                .status(result.status())
                .body(result.body());
    }
}