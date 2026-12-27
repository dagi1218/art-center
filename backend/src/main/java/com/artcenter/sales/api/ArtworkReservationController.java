package com.artcenter.sales.api;
import com.artcenter.sales.application.ArtworkReservationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ArtworkReservationController {
    private final ArtworkReservationService service;
    public ArtworkReservationController(ArtworkReservationService service) { this.service = service; }
    @PostMapping("/artworks/{artworkId}/reservations")
    public ResponseEntity<ArtworkReservationResponse> reserve(@PathVariable UUID artworkId, @Valid @RequestBody ReserveArtworkRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.reserve(artworkId, request));
    }
    @PostMapping("/purchase-agreements")
    public ResponseEntity<PurchaseAgreementResponse> agreement(@Valid @RequestBody RecordPurchaseAgreementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordAgreement(request));
    }
    @PostMapping("/reservations/{reservationId}/release")
    public ArtworkReservationResponse release(@PathVariable UUID reservationId, @Valid @RequestBody ReleaseReservationRequest request) {
        return service.release(reservationId, request);
    }
}
