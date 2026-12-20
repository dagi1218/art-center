package com.artcenter.identity.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.application.AuthCookieService;
import com.artcenter.identity.application.AuthenticationService;
import com.artcenter.identity.application.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthCookieService.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthenticationService authenticationService;

    @MockitoBean
    private JwtTokenService jwtTokenService;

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
}
