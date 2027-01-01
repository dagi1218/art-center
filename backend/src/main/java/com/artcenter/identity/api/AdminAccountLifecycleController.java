package com.artcenter.identity.api;

import com.artcenter.identity.application.AccountLifecycleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Administrative account suspension and reinstatement (ART-21).
 * Role-level suspend/revoke remains on ART-31.
 */
@RestController
@RequestMapping("/api/v1/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Account deactivation, suspension, and reinstatement")
public class AdminAccountLifecycleController {

    private final AccountLifecycleService accountLifecycleService;

    public AdminAccountLifecycleController(AccountLifecycleService accountLifecycleService) {
        this.accountLifecycleService = accountLifecycleService;
    }

    @PostMapping("/{userId}/suspend")
    @Operation(summary = "Suspend an account and record the administrator, reason, and time (ART-21)")
    public UserProfileResponse suspend(
            @PathVariable UUID userId,
            @Valid @RequestBody AccountStatusReasonRequest request
    ) {
        return accountLifecycleService.suspendAccount(userId, request.reason());
    }

    @PostMapping("/{userId}/reinstate")
    @Operation(summary = "Reinstate a deactivated or suspended account (ART-21)")
    public UserProfileResponse reinstate(
            @PathVariable UUID userId,
            @Valid @RequestBody AccountStatusReasonRequest request
    ) {
        return accountLifecycleService.reinstateAccount(userId, request.reason());
    }
}
