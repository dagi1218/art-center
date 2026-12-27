package com.artcenter.sales.infrastructure;
import com.artcenter.sales.domain.PurchaseAgreement;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface PurchaseAgreementRepository extends JpaRepository<PurchaseAgreement, UUID> {
    boolean existsByReservationId(UUID reservationId);
}
