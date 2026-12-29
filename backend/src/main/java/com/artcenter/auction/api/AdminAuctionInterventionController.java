package com.artcenter.auction.api;

import com.artcenter.auction.application.AuctionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/auctions")
public class AdminAuctionInterventionController {

    private final AuctionService auctionService;

    public AdminAuctionInterventionController(AuctionService auctionService) {
        this.auctionService = auctionService;
    }

    @PostMapping("/{auctionId}/intervene")
    public ResponseEntity<AuctionResponse> intervene(
            @PathVariable UUID auctionId,
            @Valid @RequestBody AuctionInterventionCommand command
    ) {
        AuctionResponse response = switch (command.action()) {
            case PAUSE -> auctionService.pauseAuction(auctionId, command.reason());
            case EXTEND -> auctionService.extendAuction(auctionId,
                    new ExtendAuctionRequest(command.endsAt(), command.reason()));
            case CANCEL -> auctionService.cancelAuctionByAdmin(auctionId, command.reason());
            case RECOVER -> auctionService.recoverAuction(auctionId, command.reason());
        };
        return ResponseEntity.ok(response);
    }
}
