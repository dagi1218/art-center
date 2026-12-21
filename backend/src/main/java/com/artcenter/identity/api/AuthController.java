package com.artcenter.identity.api;

import com.artcenter.identity.application.AuthCookieService;
import com.artcenter.identity.application.AuthenticationService;
import com.artcenter.identity.application.JwtTokenService;
import com.artcenter.identity.application.RegistrationService;
import com.artcenter.identity.application.EmailVerificationService;
import com.artcenter.identity.application.PhoneVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;


/**
 * Public identity endpoints for registration, verification, and authentication (ART-13..16).
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Identity", description = "Account registration, verification, and authentication")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final AuthCookieService authCookieService;
    private final JwtTokenService jwtTokenService;
    private final RegistrationService registrationService;
    private final EmailVerificationService emailVerificationService;
    private final PhoneVerificationService phoneVerificationService;

    public AuthController(
            AuthenticationService authenticationService,
            AuthCookieService authCookieService,
            JwtTokenService jwtTokenService,
            RegistrationService registrationService,
            EmailVerificationService emailVerificationService,
            PhoneVerificationService phoneVerificationService
    ) {
        this.authenticationService = authenticationService;
        this.authCookieService = authCookieService;
        this.jwtTokenService = jwtTokenService;
        this.registrationService = registrationService;
        this.emailVerificationService = emailVerificationService;
        this.phoneVerificationService = phoneVerificationService;
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password and set HttpOnly JWT cookies (ART-16)")
    public UserProfileResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response
    ) {
        AuthenticationService.LoginResult result = authenticationService.login(request);
        authCookieService.writeSessionCookies(
            response,
            result.accessToken(),
            result.refreshToken(),
            jwtTokenService.accessLifetime(),
            jwtTokenService.refreshLifetime()
        );
        return result.profile();

    }
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register an account pending email and phone verification (ART-13)")
    public UserProfileResponse register(@Valid @RequestBody RegisterRequest request) {
        return registrationService.register(request);
    }

    @PostMapping("/verify-email")
    @Operation(summary = "Confirm email ownership with a single-use verification token (ART-14)")
    public UserProfileResponse verifyEmail(@Valid @RequestBody TokenRequest request) {
        return emailVerificationService.verify(request.token());
    }

    @PostMapping("/verify-email/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Resend email verification link for an unverified account (ART-14)")
    public void resendEmailVerification(@Valid @RequestBody EmailResendRequest request) {
        emailVerificationService.resend(request.email());
    }

    @PostMapping("/sms/send")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Dispatch mandatory SMS OTP verification code (ART-15)")
    public void sendSms(@Valid @RequestBody SmsSendRequest request) {
        phoneVerificationService.sendOtp(request.phoneNumber());
    }

    @PostMapping("/sms/verify")
    @Operation(summary = "Verify mandatory phone SMS OTP code (ART-15)")
    public UserProfileResponse verifySms(@Valid @RequestBody SmsVerifyRequest request) {
        return phoneVerificationService.verify(request.phoneNumber(), request.code());
    }
}
