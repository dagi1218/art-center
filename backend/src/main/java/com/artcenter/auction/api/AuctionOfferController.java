package com.artcenter.auction.api;

import com.artcenter.auction.application.AuctionOutcomeService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auctions/{auctionId}/offers")
public class AuctionOfferController {

    private final AuctionOutcomeService auctionOutcomeService;

    public AuctionOfferController(AuctionOutcomeService auctionOutcomeService) {
        this.auctionOutcomeService = auctionOutcomeService;
    }

    @GetMapping
    public ResponseEntity<List<AuctionOfferResponse>> getOffers(@PathVariable UUID auctionId) {
        return ResponseEntity.ok(auctionOutcomeService.getOffers(auctionId));
    }

    @PostMapping("/{offerId}/response")
    public ResponseEntity<AuctionOfferResponse> respond(
            @PathVariable UUID auctionId,
            @PathVariable UUID offerId,
            @Valid @RequestBody RespondToAuctionOfferRequest request
    ) {
        return ResponseEntity.ok(auctionOutcomeService.respond(auctionId, offerId, request));
    }

    @PostMapping("/{offerId}/payment-report")
    public ResponseEntity<AuctionOfferResponse> reportPayment(
            @PathVariable UUID auctionId,
            @PathVariable UUID offerId,
            @Valid @RequestBody AuctionPaymentReportRequest request
    ) {
        return ResponseEntity.ok(auctionOutcomeService.reportPayment(auctionId, offerId, request));
    }

    @PostMapping("/{offerId}/report-failure")
    public ResponseEntity<AuctionOfferResponse> reportFailure(
            @PathVariable UUID auctionId,
            @PathVariable UUID offerId,
            @Valid @RequestBody AuctionFailureReportRequest request
    ) {
        return ResponseEntity.ok(auctionOutcomeService.reportFailure(auctionId, offerId, request));
    }
}