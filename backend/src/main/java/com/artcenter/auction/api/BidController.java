package com.artcenter.auction.api;

import com.artcenter.auction.application.BidService;
import com.artcenter.common.idempotency.application.IdempotencyResult;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auctions/{auctionId}/bids")
public class BidController {

    private final BidService bidService;

    public BidController(BidService bidService) {
        this.bidService = bidService;
    }

    @PostMapping
    public ResponseEntity<BidResponse> placeBid(
            @PathVariable UUID auctionId,
            @Valid @RequestBody PlaceBidRequest request,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey
    ) {
        IdempotencyResult<BidResponse> result =
                bidService.placeBid(auctionId, request, idempotencyKey);

        return ResponseEntity
                .status(result.status())
                .body(result.body());
    }

    @GetMapping
    public ResponseEntity<List<PublicBidResponse>> getBidHistory(
            @PathVariable UUID auctionId
    ) {
        return ResponseEntity.ok(
                bidService.getPublicBidHistory(auctionId)
        );
    }

    @DeleteMapping("/{bidId}")
    public ResponseEntity<Void> withdrawBid(
            @PathVariable UUID auctionId,
            @PathVariable UUID bidId) {

        bidService.withdrawBid(auctionId, bidId);

        return ResponseEntity.noContent().build();
    }
}