package com.artcenter.discovery.api;

import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Set;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class RecommendationPreferencesIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", POSTGRES::getDriverClassName);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    private UUID firstUserId;
    private UUID secondUserId;

    @BeforeEach
    void setUp() {
        firstUserId = createUser();
        secondUserId = createUser();
        when(currentUserPort.requireCurrentUser()).thenAnswer(invocation ->
                currentUser(firstUserId));
    }

    @Test
    void preferencesPersistPerAccountAndResetToDefaults() throws Exception {
        mockMvc.perform(get("/api/v1/discovery/preferences")
                        .with(user(firstUserId.toString()).roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredCategories").isEmpty())
                .andExpect(jsonPath("$.preferredMediums").isEmpty());

        mockMvc.perform(patch("/api/v1/discovery/preferences")
                        .with(user(firstUserId.toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "preferredCategories": [" Painting ", "Painting", "Sculpture"],
                                  "preferredMediums": [" Oil on Linen ", "Oil on Linen"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredCategories[0]").value("Painting"))
                .andExpect(jsonPath("$.preferredCategories[1]").value("Sculpture"))
                .andExpect(jsonPath("$.preferredMediums[0]").value("Oil on Linen"));

        when(currentUserPort.requireCurrentUser()).thenReturn(currentUser(secondUserId));
        mockMvc.perform(get("/api/v1/discovery/preferences")
                        .with(user(secondUserId.toString()).roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredCategories").isEmpty())
                .andExpect(jsonPath("$.preferredMediums").isEmpty());

        mockMvc.perform(patch("/api/v1/discovery/preferences")
                        .with(user(secondUserId.toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "preferredCategories": ["Photography"]
                                }
                                """.formatted(firstUserId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredCategories[0]").value("Photography"))
                .andExpect(jsonPath("$.preferredMediums").isEmpty());

        when(currentUserPort.requireCurrentUser()).thenReturn(currentUser(firstUserId));
        mockMvc.perform(get("/api/v1/discovery/preferences")
                        .with(user(firstUserId.toString()).roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredCategories[0]").value("Painting"))
                .andExpect(jsonPath("$.preferredCategories[1]").value("Sculpture"))
                .andExpect(jsonPath("$.preferredMediums[0]").value("Oil on Linen"));

        mockMvc.perform(patch("/api/v1/discovery/preferences")
                        .with(user(firstUserId.toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"preferredCategories": []}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredCategories").isEmpty())
                .andExpect(jsonPath("$.preferredMediums[0]").value("Oil on Linen"));

        mockMvc.perform(delete("/api/v1/discovery/preferences")
                        .with(user(firstUserId.toString()).roles("BUYER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredCategories").isEmpty())
                .andExpect(jsonPath("$.preferredMediums").isEmpty());

        Integer storedRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM recommendation_preferences WHERE user_id = ?",
                Integer.class,
                firstUserId
        );
        org.assertj.core.api.Assertions.assertThat(storedRows).isZero();
    }

    @Test
    void rejectsInvalidPreferenceLists() throws Exception {
        mockMvc.perform(patch("/api/v1/discovery/preferences")
                        .with(user(firstUserId.toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"preferredCategories": ["   "]}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/v1/discovery/preferences")
                        .with(user(firstUserId.toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"preferredMediums": ["This medium value is longer than fifty characters and must fail"]}
                                """))
                .andExpect(status().isBadRequest());

        String twentyOneItems = java.util.stream.IntStream.range(0, 21)
                .mapToObj(index -> "\"Category " + index + "\"")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
        mockMvc.perform(patch("/api/v1/discovery/preferences")
                        .with(user(firstUserId.toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferredCategories\":" + twentyOneItems + "}"))
                .andExpect(status().isBadRequest());
    }

    private UUID createUser() {
        UUID userId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO users (id, email, first_name, last_name, email_verified, phone_verified, account_status)
                VALUES (?, ?, 'Test', 'User', TRUE, TRUE, 'ACTIVE')
                """, userId, userId + "@example.com");
        return userId;
    }

    private AuthenticatedUserSummary currentUser(UUID userId) {
        return new AuthenticatedUserSummary(
                userId,
                userId + "@example.com",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER")
        );
    }
}
