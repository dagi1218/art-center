package com.artcenter.sales.infrastructure;
import com.artcenter.sales.domain.ArtworkReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;
public interface ArtworkReservationRepository extends JpaRepository<ArtworkReservation, UUID> {
    Optional<ArtworkReservation> findByArtworkIdAndStatus(UUID artworkId, String status);
}
