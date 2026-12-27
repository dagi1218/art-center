package com.artcenter.sales.infrastructure;

import com.artcenter.sales.domain.CommissionRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CommissionRequestRepository
        extends JpaRepository<CommissionRequest, UUID> {
    List<CommissionRequest> findAllByBuyerIdOrArtistIdOrderByUpdatedAtDesc(UUID buyerId, UUID artistId);
}
