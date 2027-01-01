package com.artcenter.discovery.infrastructure;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RecommendationPreferencesMigrationIntegrationTest {

    @Test
    void migrationCreatesIsolatedPreferenceRowsWithEmptyDefaults(@TempDir Path migrationDirectory)
            throws Exception {
        String databaseName = "recommendation_preferences_" + UUID.randomUUID().toString().replace("-", "");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + databaseName + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE TABLE users (id UUID PRIMARY KEY)");

        String migrationName = "V202612260714__ART_75_recommendation_preferences.sql";
        try (InputStream migration = getClass().getClassLoader()
                .getResourceAsStream("db/migration/" + migrationName)) {
            if (migration == null) {
                throw new IllegalStateException("Recommendation preferences migration resource is missing.");
            }
            Files.copy(migration, migrationDirectory.resolve(migrationName));
        }

        String location = "filesystem:" + migrationDirectory.toAbsolutePath().toString().replace('\\', '/');
        Flyway.configure()
                .dataSource(dataSource)
                .locations(location)
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load()
                .migrate();

        UUID firstUserId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO users (id) VALUES (?), (?)", firstUserId, secondUserId);
        jdbcTemplate.update(
                "INSERT INTO recommendation_preferences (user_id) VALUES (?), (?)",
                firstUserId,
                secondUserId
        );

        assertThat(jdbcTemplate.queryForObject(
                "SELECT preferred_categories FROM recommendation_preferences WHERE user_id = ?",
                String.class,
                firstUserId
        )).isEqualTo("[]");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT preferred_mediums FROM recommendation_preferences WHERE user_id = ?",
                String.class,
                firstUserId
        )).isEqualTo("[]");

        jdbcTemplate.update("""
                UPDATE recommendation_preferences
                SET preferred_categories = '["Painting"]',
                    preferred_mediums = '["Oil"]'
                WHERE user_id = ?
                """, firstUserId);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT preferred_categories FROM recommendation_preferences WHERE user_id = ?",
                String.class,
                firstUserId
        )).isEqualTo("[\"Painting\"]");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT preferred_categories FROM recommendation_preferences WHERE user_id = ?",
                String.class,
                secondUserId
        )).isEqualTo("[]");
    }
}
