package com.artcenter.common.ports;

import java.util.UUID;

public interface AuctionModerationPort {
    void cancelAuction(UUID auctionId, UUID reportId);
    void restoreAuctionAfterAppeal(UUID auctionId, UUID enforcementId, UUID reviewerId);
}