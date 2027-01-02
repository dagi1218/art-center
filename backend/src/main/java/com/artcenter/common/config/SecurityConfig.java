package com.artcenter.common.config;

import com.artcenter.common.exception.ApiError;
import com.artcenter.identity.application.JwtCookieAuthenticationFilter;
import com.artcenter.identity.application.JwtTokenService;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.artcenter.common.config.CorrelationIdFilter;
import org.slf4j.MDC;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Central Spring Security baseline enforcing server-side auth and CORS rules.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${artcenter.cors.allowed-origins:http://localhost:3000}")
    private String allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectMapper objectMapper,
            ObjectProvider<JwtTokenService> jwtTokenService,
            ObjectProvider<UserAccountRepository> userAccountRepository,
            ObjectProvider<UserRoleRepository> userRoleRepository,
            ObjectProvider<RefreshTokenRepository> refreshTokenRepository
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(response.getWriter(), new ApiError(
                                    Instant.now(),
                                    HttpStatus.UNAUTHORIZED.value(),
                                    "Unauthorized",
                                    "UNAUTHENTICATED",
                                    "Authentication is required.",
                                    request.getRequestURI(),
                                    null,
                                    MDC.get(CorrelationIdFilter.MDC_KEY)
                            ));
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(response.getWriter(), new ApiError(
                                    Instant.now(),
                                    HttpStatus.FORBIDDEN.value(),
                                    "Forbidden",
                                    "FORBIDDEN",
                                    "You do not have permission to perform this operation.",
                                    request.getRequestURI(),
                                    null,
                                    MDC.get(CorrelationIdFilter.MDC_KEY)
                            ));
                        }))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/institutions/mine").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/discovery/search").permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/discovery/trending",
                                "/api/v1/discovery/popular",
                                "/api/v1/discovery/recommendations/similar-by-image"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/institutions", "/api/v1/institutions/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/artists/me/profile").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/users/*/badges").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/artists/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/artists/*/reviews").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/curators/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/exhibitions/favorites").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/exhibitions", "/api/v1/exhibitions/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/artworks/mine", "/api/v1/artworks/submissions/**", "/api/v1/artworks/sensitive-changes/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/artworks/*/media/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/artworks/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auctions", "/api/v1/auctions/*", "/api/v1/auctions/*/bids").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers(
                                "/api/v1/health",
                                "/api/v1/auth/**",
                                "/oauth2/**",
                                "/login/oauth2/**",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness"
                        ).permitAll()
                        .requestMatchers("/actuator/health/dependencies").hasRole("ADMIN")
                        .anyRequest().authenticated()
                );

        http.addFilterBefore(
                new SameOriginCsrfFilter(parseAllowedOrigins(), objectMapper),
                UsernamePasswordAuthenticationFilter.class
        );

        JwtTokenService tokens = jwtTokenService.getIfAvailable();
        UserAccountRepository users = userAccountRepository.getIfAvailable();
        UserRoleRepository roles = userRoleRepository.getIfAvailable();
        RefreshTokenRepository refreshTokens = refreshTokenRepository.getIfAvailable();
        if (tokens != null && users != null && roles != null && refreshTokens != null) {
            http.addFilterBefore(
                    new JwtCookieAuthenticationFilter(tokens, users, roles, refreshTokens),
                    UsernamePasswordAuthenticationFilter.class
            );
        }

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(parseAllowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private List<String> parseAllowedOrigins() {
        return Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
    
}
