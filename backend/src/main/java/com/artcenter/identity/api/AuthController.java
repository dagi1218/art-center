package com.artcenter.identity.api;

import com.artcenter.identity.application.AuthCookieService;
import com.artcenter.identity.application.AuthenticationService;
import com.artcenter.identity.application.JwtTokenService;
import com.artcenter.identity.application.RegistrationService;
import com.artcenter.identity.application.EmailVerificationService;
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
import com.artcenter.identity.application.RegistrationService;


/**
 * Public identity endpoints. Authentication is implemented in ART-16.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Identity", description = "Account registration, verification, and authentication")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final AuthCookieService authCookieService;
    private final JwtTokenService jwtTokenService;

    public AuthController(
            AuthenticationService authenticationService,
            AuthCookieService authCookieService,
            JwtTokenService jwtTokenService
    ) {
        this.authenticationService = authenticationService;
        this.authCookieService = authCookieService;
        this.jwtTokenService = jwtTokenService;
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
    private final RegistrationService registrationService;
    private final EmailVerificationService emailVerificationService;

    public AuthController(
            RegistrationService registrationService,
            EmailVerificationService emailVerificationService
    ) {
        this.registrationService = registrationService;
        this.emailVerificationService = emailVerificationService;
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
}
