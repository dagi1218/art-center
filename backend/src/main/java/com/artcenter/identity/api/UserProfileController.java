package com.artcenter.identity.api;

import com.artcenter.identity.application.CurrentAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated basic account profile updates (ART-120).
 */
@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Identity", description = "Basic account profile")
public class UserProfileController {

    private final CurrentAccountService currentAccountService;

    public UserProfileController(CurrentAccountService currentAccountService) {
        this.currentAccountService = currentAccountService;
    }

    @PatchMapping("/me")
    @Operation(summary = "Update the current user's basic account profile (ART-120)")
    public UserProfileResponse updateProfile(@Valid @RequestBody UpdateUserProfileRequest request) {
        return currentAccountService.updateProfile(request);
    }
}
