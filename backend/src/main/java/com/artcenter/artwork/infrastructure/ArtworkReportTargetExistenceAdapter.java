package com.artcenter.artwork.infrastructure;

import com.artcenter.common.ports.ReportTargetExistencePort;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ArtworkReportTargetExistenceAdapter implements ReportTargetExistencePort {
    private final ArtworkRepository artworkRepository;

    public ArtworkReportTargetExistenceAdapter(ArtworkRepository artworkRepository) {
        this.artworkRepository = artworkRepository;
    }

    @Override
    public String supportedTargetType() {
        return "ARTWORK";
    }

    @Override
    public boolean exists(UUID targetId) {
        return artworkRepository.existsById(targetId);
    }
}
