package com.artcenter.sales.api;

import com.artcenter.sales.application.CommissionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/commissions")
public class CommissionController {

    private final CommissionService commissionService;

    public CommissionController(CommissionService commissionService) {
        this.commissionService = commissionService;
    }

    @PostMapping
    public ResponseEntity<CommissionResponse> createCommission(
            @Valid @RequestBody CreateCommissionRequest request
    ) {
        CommissionResponse response =
                commissionService.createCommission(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PatchMapping("/{commissionId}")
    public ResponseEntity<CommissionResponse> updateCommission(
            @PathVariable UUID commissionId,
            @Valid @RequestBody UpdateCommissionRequest request
    ) {
        CommissionResponse response =
                commissionService.updateCommission(commissionId, request);

        return ResponseEntity.ok(response);
    }
}
