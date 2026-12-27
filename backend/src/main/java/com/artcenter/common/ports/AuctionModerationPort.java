package com.artcenter.common.ports;

import java.util.UUID;

public interface AuctionModerationPort {
    void cancelAuction(UUID auctionId, UUID reportId);
}