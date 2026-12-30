package com.artcenter.identity.api;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthCookieService;
import com.artcenter.identity.application.AuthenticationService;
import com.artcenter.identity.application.CurrentAccountService;
import com.artcenter.identity.application.JwtTokenService;
import com.artcenter.identity.application.RegistrationService;
import com.artcenter.identity.application.EmailVerificationService;
import com.artcenter.identity.application.GoogleOAuthService;
import com.artcenter.identity.application.AccountLifecycleService;
import com.artcenter.identity.application.PasswordRecoveryService;
import com.artcenter.identity.application.PhoneVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;


/**
 * Identity endpoints for registration, verification, authentication, recovery, and the current account.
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
    private final CurrentAccountService currentAccountService;
    private final PasswordRecoveryService passwordRecoveryService;
    private final AccountLifecycleService accountLifecycleService;
    private final GoogleOAuthService googleOAuthService;

    public AuthController(
            AuthenticationService authenticationService,
            AuthCookieService authCookieService,
            JwtTokenService jwtTokenService,
            RegistrationService registrationService,
            EmailVerificationService emailVerificationService,
            PhoneVerificationService phoneVerificationService,
            CurrentAccountService currentAccountService,
            PasswordRecoveryService passwordRecoveryService,
            AccountLifecycleService accountLifecycleService,
            GoogleOAuthService googleOAuthService
    ) {
        this.authenticationService = authenticationService;
        this.authCookieService = authCookieService;
        this.jwtTokenService = jwtTokenService;
        this.registrationService = registrationService;
        this.emailVerificationService = emailVerificationService;
        this.phoneVerificationService = phoneVerificationService;
        this.currentAccountService = currentAccountService;
        this.passwordRecoveryService = passwordRecoveryService;
        this.accountLifecycleService = accountLifecycleService;
        this.googleOAuthService = googleOAuthService;
    }

    @PostMapping("/reactivate")
    @Operation(summary = "Reactivate a temporarily deactivated account with email and password (ART-21)")
    public UserProfileResponse reactivate(@Valid @RequestBody LoginRequest request) {
        return accountLifecycleService.reactivateOwnAccount(request);
    }

    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Request a password recovery email without revealing whether the account exists (ART-19)")
    public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordRecoveryService.requestReset(request.email());
    }

    @PostMapping("/password/reset")
    @Operation(summary = "Reset the password with a single-use recovery token and revoke existing sessions (ART-19)")
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordRecoveryService.resetPassword(request.token(), request.newPassword());
    }

    @GetMapping("/me")
    @Operation(summary = "Get the current authenticated account and active roles (ART-17, ART-20)")
    public UserProfileResponse currentAccount() {
        return currentAccountService.currentProfile();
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

    @PostMapping("/refresh")
    @Operation(summary = "Rotate the short-lived access JWT using the HttpOnly refresh cookie (ART-18)")
    public UserProfileResponse refresh(HttpServletRequest request, HttpServletResponse response) {
        try {
            AuthenticationService.LoginResult result = authenticationService.refresh(
                    authCookieService.readCookie(request, JwtTokenService.REFRESH_COOKIE).orElse(null)
            );
            authCookieService.writeSessionCookies(
                    response,
                    result.accessToken(),
                    result.refreshToken(),
                    jwtTokenService.accessLifetime(),
                    jwtTokenService.refreshLifetime()
            );
            return result.profile();
        } catch (DomainException ex) {
            if (ex.getStatus() == HttpStatus.UNAUTHORIZED) {
                authCookieService.clearSessionCookies(response);
            }
            throw ex;
        }
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Terminate the current session and revoke its refresh token (ART-18)")
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        authenticationService.logout(
                authCookieService.readCookie(request, JwtTokenService.REFRESH_COOKIE).orElse(null),
                authCookieService.readCookie(request, JwtTokenService.ACCESS_COOKIE).orElse(null)
        );
        authCookieService.clearSessionCookies(response);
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

    @PostMapping("/oauth/phone")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Enroll a phone number after Google sign-in when verification is still required (ART-23)")
    public void enrollOAuthPhone(@Valid @RequestBody OAuthPhoneRequest request) {
        googleOAuthService.enrollPhone(request.ticket(), request.phoneNumber());
    }
}
