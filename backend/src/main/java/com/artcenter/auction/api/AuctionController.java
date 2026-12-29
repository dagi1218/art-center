package com.artcenter.auction.api;

import com.artcenter.auction.application.AuctionService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auctions")
public class AuctionController {

    private final AuctionService auctionService;

    public AuctionController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @GetMapping
    public ResponseEntity<List<AuctionResponse>> listAuctions(
            @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(auctionService.listPublicAuctions(status));
    }

    @GetMapping("/{auctionId}")
    public ResponseEntity<AuctionResponse> getAuction(@PathVariable UUID auctionId) {
        return ResponseEntity.ok(auctionService.getAuctionById(auctionId));
    }

    @PostMapping
    public ResponseEntity<AuctionResponse> createAuction(
            @Valid @RequestBody CreateAuctionRequest request
    ) {
        AuctionResponse response =
                auctionService.createAuction(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @PatchMapping("/{auctionId}/approve")
    public ResponseEntity<AuctionResponse> approveAuction(
            @PathVariable UUID auctionId
    ) {
        AuctionResponse response = auctionService.approveAuction(auctionId);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{auctionId}/reject")
    public ResponseEntity<AuctionResponse> rejectAuction(
            @PathVariable UUID auctionId
    ) {
        AuctionResponse response = auctionService.rejectAuction(auctionId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{auctionId}/cancel")
    public ResponseEntity<AuctionResponse> cancelAuction(
            @PathVariable UUID auctionId,
            @Valid @RequestBody CancelAuctionRequest request
    ) {
        return ResponseEntity.ok(auctionService.cancelAuction(auctionId, request.reason()));
    }

    @PostMapping("/{auctionId}/pause")
    public ResponseEntity<AuctionResponse> pauseAuction(
            @PathVariable UUID auctionId,
            @Valid @RequestBody AuctionInterventionRequest request
    ) {
        return ResponseEntity.ok(auctionService.pauseAuction(auctionId, request.reason()));
    }

    @PostMapping("/{auctionId}/extend")
    public ResponseEntity<AuctionResponse> extendAuction(
            @PathVariable UUID auctionId,
            @Valid @RequestBody ExtendAuctionRequest request
    ) {
        return ResponseEntity.ok(auctionService.extendAuction(auctionId, request));
    }

    @PostMapping("/{auctionId}/recover")
    public ResponseEntity<AuctionResponse> recoverAuction(
            @PathVariable UUID auctionId,
            @Valid @RequestBody AuctionInterventionRequest request
    ) {
        return ResponseEntity.ok(auctionService.recoverAuction(auctionId, request.reason()));
    }

    @PutMapping("/{auctionId}/pricing")
    public ResponseEntity<AuctionResponse> updateAuctionPricing(
            @PathVariable UUID auctionId,
            @Valid @RequestBody UpdateAuctionPricingRequest request
    ) {
        AuctionResponse response =
                auctionService.updateAuctionPricing(auctionId, request);

        return ResponseEntity.ok(response);
    }
}
