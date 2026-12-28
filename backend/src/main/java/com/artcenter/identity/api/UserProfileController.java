package com.artcenter.identity.api;

import com.artcenter.identity.application.AccountLifecycleService;
import com.artcenter.identity.application.AuthCookieService;
import com.artcenter.identity.application.CurrentAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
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
    private final AccountLifecycleService accountLifecycleService;
    private final AuthCookieService authCookieService;

    public UserProfileController(
            CurrentAccountService currentAccountService,
            AccountLifecycleService accountLifecycleService,
            AuthCookieService authCookieService
    ) {
        this.currentAccountService = currentAccountService;
        this.accountLifecycleService = accountLifecycleService;
        this.authCookieService = authCookieService;
    }

    @PostMapping("/me/deactivate")
    @Operation(summary = "Temporarily deactivate the current account (ART-21)")
    public UserProfileResponse deactivate(HttpServletResponse response) {
        UserProfileResponse profile = accountLifecycleService.deactivateCurrentAccount();
        authCookieService.clearSessionCookies(response);
        return profile;
    }

    @PatchMapping("/me")
    @Operation(summary = "Update the current user's basic account profile (ART-120)")
    public UserProfileResponse updateProfile(@Valid @RequestBody UpdateUserProfileRequest request) {
        return currentAccountService.updateProfile(request);
    }
}
