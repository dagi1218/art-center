package com.artcenter.auction.infrastructure;

import com.artcenter.common.ports.ReportTargetExistencePort;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AuctionReportTargetExistenceAdapter implements ReportTargetExistencePort {
    private final AuctionRepository auctionRepository;

    public AuctionReportTargetExistenceAdapter(AuctionRepository auctionRepository) {
        this.auctionRepository = auctionRepository;
    }

    @Override
    public String supportedTargetType() {
        return "AUCTION";
    }

    @Override
    public boolean exists(UUID targetId) {
        return auctionRepository.existsById(targetId);
    }
}
