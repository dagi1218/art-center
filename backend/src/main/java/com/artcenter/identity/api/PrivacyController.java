package com.artcenter.identity.api;

import com.artcenter.identity.application.AuthCookieService;
import com.artcenter.identity.application.PrivacyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Personal-data access, export, deletion, and anonymization (ART-22, ART-97).
 */
@RestController
@RequestMapping("/api/v1/privacy")
@Tag(name = "Identity", description = "Personal data access, export, deletion, and anonymization")
public class PrivacyController {

    private final PrivacyService privacyService;
    private final AuthCookieService authCookieService;

    public PrivacyController(PrivacyService privacyService, AuthCookieService authCookieService) {
        this.privacyService = privacyService;
        this.authCookieService = authCookieService;
    }

    @GetMapping("/me")
    @Operation(summary = "View personal data held for the current account (ART-97)")
    public Map<String, Object> currentPersonalData() {
        return privacyService.currentPersonalData();
    }

    @GetMapping("/requests")
    @Operation(summary = "List the current account's privacy requests (ART-97)")
    public List<PrivacyRequestResponse> currentRequests() {
        return privacyService.currentRequests();
    }

    @GetMapping("/requests/{requestId}")
    @Operation(summary = "Get one privacy request and its processing status (ART-97)")
    public PrivacyRequestResponse currentRequest(@PathVariable UUID requestId) {
        return privacyService.currentRequest(requestId);
    }

    @PostMapping("/export")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Request a personal data export bundle (ART-97)")
    public PrivacyRequestResponse export(@Valid @RequestBody PrivacyPasswordRequest request) {
        return privacyService.exportPersonalData(request.password());
    }

    @PostMapping("/delete")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Request account deletion or eligible anonymization (ART-22, ART-97)")
    public PrivacyRequestResponse delete(
            @Valid @RequestBody PrivacyDeleteRequest request,
            HttpServletResponse response
    ) {
        PrivacyRequestResponse result = privacyService.processDeletionOrAnonymization(request);
        authCookieService.clearSessionCookies(response);
        return result;
    }
}
