package com.artcenter.identity.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthCookieService.class})
class AuthControllerTest {

    private static final String VALID_JSON = """
            {
              "firstName": "Betsinat",
              "lastName": "Betesfa",
              "email": "Betsi@gmail.com",
              "phoneNumber": "+251912345678",
              "password": "StrongPassword123!"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthenticationService authenticationService;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private RegistrationService registrationService;

    @MockitoBean
    private EmailVerificationService emailVerificationService;

    @MockitoBean
    private PhoneVerificationService phoneVerificationService;

    @MockitoBean
    private CurrentAccountService currentAccountService;

    @MockitoBean
    private PasswordRecoveryService passwordRecoveryService;

    @MockitoBean
    private AccountLifecycleService accountLifecycleService;

    @MockitoBean
    private GoogleOAuthService googleOAuthService;

    @Test
    void loginReturnsProfileAndHttpOnlyCookies() throws Exception {
        UUID userId = UUID.randomUUID();
        when(authenticationService.login(any())).thenReturn(new AuthenticationService.LoginResult(
                new UserProfileResponse(
                        userId,
                        "abebe@example.com",
                        "+251912345678",
                        "Abebe",
                        "Bikila",
                        true,
                        true,
                        "ACTIVE",
                        Set.of("BUYER")
                ),
                "access-token",
                "refresh-token"
        ));
        when(jwtTokenService.accessLifetime()).thenReturn(Duration.ofMinutes(15));
        when(jwtTokenService.refreshLifetime()).thenReturn(Duration.ofDays(7));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"abebe@example.com","password":"StrongPassword123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.roles[0]").value("BUYER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(cookie().httpOnly("artcenter_access", true))
                .andExpect(cookie().httpOnly("artcenter_refresh", true))
                .andExpect(cookie().sameSite("artcenter_access", "Lax"))
                .andExpect(cookie().sameSite("artcenter_refresh", "Lax"))
                .andExpect(cookie().value("artcenter_access", "access-token"))
                .andExpect(cookie().value("artcenter_refresh", "refresh-token"));
    }

    @Test
    void invalidCredentialsReturn401() throws Exception {
        when(authenticationService.login(any())).thenThrow(new DomainException(
                HttpStatus.UNAUTHORIZED,
                "INVALID_CREDENTIALS",
                "Invalid email or password."
        ));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"abebe@example.com","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(cookie().doesNotExist("artcenter_access"));
    }

    @Test
    void unverifiedAccountReturns403() throws Exception {
        when(authenticationService.login(any())).thenThrow(new DomainException(
            HttpStatus.FORBIDDEN,
            "ACCOUNT_NOT_VERIFIED",
            "This account is not permitted to authenticate until verification is complete."
        ));

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"abebe@example.com","password":"StrongPassword123!"}
                    """))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_VERIFIED"));
    }
    @Test
    void refreshReturnsProfileAndRotatedCookies() throws Exception {
        UUID userId = UUID.randomUUID();
        when(authenticationService.refresh("refresh-token")).thenReturn(new AuthenticationService.LoginResult(
                new UserProfileResponse(
                        userId,
                        "abebe@example.com",
                        "+251912345678",
                        "Abebe",
                        "Bikila",
                        true,
                        true,
                        "ACTIVE",
                        Set.of("BUYER")
                ),
                "new-access-token",
                "new-refresh-token"
        ));
        when(jwtTokenService.accessLifetime()).thenReturn(Duration.ofMinutes(15));
        when(jwtTokenService.refreshLifetime()).thenReturn(Duration.ofDays(7));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("artcenter_refresh", "refresh-token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(cookie().httpOnly("artcenter_access", true))
                .andExpect(cookie().value("artcenter_access", "new-access-token"))
                .andExpect(cookie().value("artcenter_refresh", "new-refresh-token"));
    }

    @Test
    void refreshWithoutAValidSessionReturns401() throws Exception {
        when(authenticationService.refresh(null)).thenThrow(new DomainException(
                HttpStatus.UNAUTHORIZED,
                "UNAUTHENTICATED",
                "Authentication is required."
        ));

        mockMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(cookie().maxAge("artcenter_access", 0))
                .andExpect(cookie().maxAge("artcenter_refresh", 0));
    }

    @Test
    void logoutClearsSessionCookies() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(new Cookie("artcenter_refresh", "refresh-token")))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("artcenter_access", 0))
                .andExpect(cookie().maxAge("artcenter_refresh", 0));
    }

    @Test
    void logoutWithoutASessionReturns401() throws Exception {
        doThrow(new DomainException(
                HttpStatus.UNAUTHORIZED,
                "UNAUTHENTICATED",
                "Authentication is required."
        )).when(authenticationService).logout(null, null);

        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void currentAccountRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void currentAccountReturnsProfileForAuthenticatedUser() throws Exception {
        UUID userId = UUID.randomUUID();
        when(currentAccountService.currentProfile()).thenReturn(new UserProfileResponse(
                userId,
                "abebe@example.com",
                "+251912345678",
                "Abebe",
                "Bikila",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER", "ARTIST")
        ));

        mockMvc.perform(get("/api/v1/auth/me").with(user(userId.toString()).roles("BUYER", "ARTIST")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.roles").isArray())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void registrationReturns201WithPendingProfile() throws Exception {
        UUID userId = UUID.randomUUID();
        when(registrationService.register(any())).thenReturn(new UserProfileResponse(
            userId,
            "AAronAbiyu@example.com",
            "+251912345678",
            "Aaron",
            "Abiyu",
            false,
            false,
            "PENDING_VERIFICATION",
            Set.of("BUYER")
        ));

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(userId.toString()))
            .andExpect(jsonPath("$.emailVerified").value(false))
            .andExpect(jsonPath("$.phoneVerified").value(false))
            .andExpect(jsonPath("$.accountStatus").value("PENDING_VERIFICATION"))
            .andExpect(jsonPath("$.roles[0]").value("BUYER"));
    }

    @Test
    void invalidRegistrationReturnsValidationError() throws Exception {
        String invalidJson = """
                {
                  "firstName": "",
                  "lastName": "Nate",
                  "email": "not-an-email",
                  "phoneNumber": "0912345678",
                  "password": "short"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(invalidJson))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.fieldErrors.firstName").exists())
            .andExpect(jsonPath("$.fieldErrors.email").exists())
            .andExpect(jsonPath("$.fieldErrors.phoneNumber").exists())
            .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void duplicateEmailReturns409Conflict() throws Exception {
        when(registrationService.register(any())).thenThrow(new DomainException(
            HttpStatus.CONFLICT,
            "EMAIL_ALREADY_REGISTERED",
            "An account with this email address already exists."
        ));

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_JSON))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void verifyEmailReturnsUpdatedProfile() throws Exception {
        UUID userId = UUID.randomUUID();
        when(emailVerificationService.verify("valid-email-token-1234")).thenReturn(new UserProfileResponse(
            userId,
            "obssa@example.com",
            "+251912345678",
            "Obssa",
            "Degefu",
            true,
            false,
            "PENDING_VERIFICATION",
            Set.of("BUYER")
        ));

        mockMvc.perform(post("/api/v1/auth/verify-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"valid-email-token-1234\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.emailVerified").value(true))
            .andExpect(jsonPath("$.phoneVerified").value(false))
            .andExpect(jsonPath("$.accountStatus").value("PENDING_VERIFICATION"));
    }

    @Test
    void invalidEmailTokenReturns400() throws Exception {
        when(emailVerificationService.verify(any())).thenThrow(new DomainException(
            HttpStatus.BAD_REQUEST,
            "INVALID_OR_EXPIRED_EMAIL_TOKEN",
            "The email verification token is invalid or has expired."
        ));

        mockMvc.perform(post("/api/v1/auth/verify-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"this-token-is-long-enough\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_EMAIL_TOKEN"));
    }

    @Test
    void smsSendReturns202AndVerifyReturnsProfile() throws Exception {
        UUID userId = UUID.randomUUID();
        when(phoneVerificationService.verify("+251912345678", "482910")).thenReturn(new UserProfileResponse(
            userId,
            "obssa@example.com",
            "+251912345678",
            "Obssa",
            "Degefu",
            true,
            true,
            "ACTIVE",
            Set.of("BUYER")
        ));

        mockMvc.perform(post("/api/v1/auth/sms/send")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phoneNumber\":\"+251912345678\"}"))
            .andExpect(status().isAccepted());

        mockMvc.perform(post("/api/v1/auth/sms/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phoneNumber\":\"+251912345678\",\"code\":\"482910\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.phoneVerified").value(true))
            .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));
    }

    @Test
    void smsRateLimitReturns429() throws Exception {
        org.mockito.Mockito.doThrow(new DomainException(
            HttpStatus.TOO_MANY_REQUESTS,
            "SMS_OTP_RATE_LIMITED",
            "Please wait before requesting another verification code."
        )).when(phoneVerificationService).sendOtp("+251912345678");

        mockMvc.perform(post("/api/v1/auth/sms/send")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phoneNumber\":\"+251912345678\"}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value("SMS_OTP_RATE_LIMITED"));
    }

    @Test
    void resendEmailVerificationReturnsAccepted() throws Exception {
        mockMvc.perform(post("/api/v1/auth/verify-email/resend")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"abebe@example.com\"}"))
            .andExpect(status().isAccepted());
    }

    @Test
    void forgotPasswordReturnsAcceptedWithoutAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password/forgot")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"unknown@example.com\"}"))
            .andExpect(status().isAccepted());
    }

    @Test
    void forgotPasswordRejectsInvalidEmail() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password/forgot")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"not-an-email\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void resetPasswordReturnsOk() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password/reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"reset-token\",\"newPassword\":\"NewStrongPass1!\"}"))
            .andExpect(status().isOk());
    }

    @Test
    void resetPasswordRejectsShortPassword() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password/reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"reset-token\",\"newPassword\":\"short\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
