package com.artcenter.nfr;

import com.artcenter.common.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class NfrMaintainabilityTest {

    @Test
    void passwordEncoderUsesAdaptiveBcryptCostTwelve() {
        PasswordEncoder encoder = new SecurityConfig().passwordEncoder();
        assertThat(encoder).isInstanceOf(BCryptPasswordEncoder.class);
        String hash = encoder.encode("StrongPassword123!");
        assertThat(hash).matches("^\\$2[aby]\\$12\\$.+");
        assertThat(encoder.matches("StrongPassword123!", hash)).isTrue();
    }

    @Test
    void productionProfileRequiresSecureCookiesAndExternalSecrets() throws IOException {
        String prod = read(backendRoot().resolve("src/main/resources/application-prod.yml"));
        assertThat(prod).contains("cookie-secure: ${AUTH_COOKIE_SECURE:true}");
        assertThat(prod).contains("jwt-secret: ${JWT_SECRET}");
        assertThat(prod).doesNotContain("dev-only-jwt-secret");
        assertThat(prod).contains("starttls:");
        assertThat(prod).contains("enable: ${MAIL_SMTP_STARTTLS:true}");

        String compose = read(repoRoot().resolve("docker-compose.prod.yml"));
        assertThat(compose).contains("AUTH_COOKIE_SECURE: ${AUTH_COOKIE_SECURE:-true}");
        assertThat(compose).contains("MAIL_SMTP_STARTTLS: \"true\"");
        assertThat(compose).contains("SPRING_PROFILES_ACTIVE: prod");
    }

    @Test
    void structuredLogsApiContractAndRecoveryDocsArePresent() throws IOException {
        String applicationYml = read(backendRoot().resolve("src/main/resources/application.yml"));
        assertThat(applicationYml).contains("correlationId=%X{correlationId:-N/A}");
        assertThat(applicationYml).contains("jobExecutionId=%X{jobExecutionId:-N/A}");

        String openApi = read(repoRoot().resolve("docs/api/openapi.yaml"));
        assertThat(openApi).contains("openapi: 3.0.3");
        assertThat(openApi).contains("version: 1.0.0");

        assertThat(repoRoot().resolve("docs/architecture.md")).exists();
        assertThat(repoRoot().resolve("docs/api/conventions.md")).exists();
        assertThat(repoRoot().resolve("docs/operations/database-backup-recovery.md")).exists();
        assertThat(repoRoot().resolve("docs/deployment.md")).exists();
        assertThat(repoRoot().resolve("scripts/backup-database.ps1")).exists();
        assertThat(repoRoot().resolve("scripts/restore-database.ps1")).exists();
        assertThat(repoRoot().resolve(".github/workflows/ci.yml")).exists();
    }

    @Test
    void identityModuleDoesNotImportOtherModulesInfrastructure() throws IOException {
        Path identityRoot = backendRoot().resolve("src/main/java/com/artcenter/identity");
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(identityRoot)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                try {
                    String source = Files.readString(path, StandardCharsets.UTF_8);
                    for (String line : source.split("\\R")) {
                        String trimmed = line.trim();
                        if (trimmed.startsWith("import com.artcenter.")
                                && trimmed.contains(".infrastructure.")
                                && !trimmed.startsWith("import com.artcenter.identity.infrastructure.")) {
                            violations.add(path.getFileName() + ": " + trimmed);
                        }
                    }
                } catch (IOException ex) {
                    throw new IllegalStateException(ex);
                }
            });
        }
        assertThat(violations).isEmpty();
    }

    @Test
    void commercialAuthorizationAndAuctionRulesHaveIndependentUnitCoverage() {
        assertThat(backendRoot().resolve("src/test/java/com/artcenter/auction/application/BidEligibilityValidatorTest.java"))
                .exists();
        assertThat(backendRoot().resolve("src/test/java/com/artcenter/identity/application/AuthorizationServiceTest.java"))
                .exists();
        assertThat(backendRoot().resolve("src/test/java/com/artcenter/sales/domain/CommercialTransactionTest.java"))
                .exists();
        assertThat(backendRoot().resolve("src/test/java/com/artcenter/auction/domain/AuctionSaleOfferTest.java"))
                .exists();
        assertThat(backendRoot().resolve("src/test/java/com/artcenter/artwork/application/ArtworkVisibilityPolicyTest.java"))
                .exists();
    }

    @Test
    void discoveryReferenceImagesAreValidatedInMemoryAndNotWrittenToDisk() throws IOException {
        String routes = read(repoRoot().resolve("discovery/app/api/routes.py"));
        String recommender = read(repoRoot().resolve("discovery/app/services/image_recommender.py"));
        assertThat(routes).contains("await file.read");
        assertThat(routes).contains("validate_reference_image");
        assertThat(routes.toLowerCase(Locale.ROOT))
                .doesNotContain("write(", "save(", "tempfile", "namedtemporaryfile", "open(");
        assertThat(recommender).contains("def validate_reference_image");
        assertThat(recommender).contains("Image.open(BytesIO(image_bytes))");
        assertThat(recommender.toLowerCase(Locale.ROOT)).doesNotContain("write(", "save(", "tempfile");
    }

    @Test
    void rolesNotificationsAndDiscoveryRemainExtensibleWithoutSeparateAccounts() throws IOException {
        String roles = read(backendRoot().resolve(
                "src/main/java/com/artcenter/identity/application/RoleAssignmentService.java"));
        assertThat(roles).contains("BUYER", "ARTIST", "CURATOR", "INSTITUTION_REP", "ADMIN");

        String categories = read(backendRoot().resolve(
                "src/main/java/com/artcenter/communication/domain/NotificationCategory.java"));
        assertThat(categories).contains("MESSAGES", "TRANSACTIONS", "AUCTIONS", "SECURITY");

        assertThat(backendRoot().resolve(
                "src/main/java/com/artcenter/discovery/application/DiscoveryIntegrationPort.java")).exists();
        assertThat(backendRoot().resolve(
                "src/main/java/com/artcenter/common/ports/EmailSenderPort.java")).exists();
        assertThat(backendRoot().resolve(
                "src/main/java/com/artcenter/common/ports/SmsSenderPort.java")).exists();
        assertThat(backendRoot().resolve(
                "src/main/java/com/artcenter/common/ports/MediaStoragePort.java")).exists();

        String auctionScheduler = read(backendRoot().resolve(
                "src/main/java/com/artcenter/auction/application/AuctionSchedulingService.java"));
        assertThat(auctionScheduler).contains("Auction scheduling job failed");
        assertThat(backendRoot().resolve(
                "src/main/java/com/artcenter/admin/api/NotificationGenerationAdminController.java")).exists();
        assertThat(backendRoot().resolve(
                "src/main/java/com/artcenter/admin/api/EmailDeliveryAdminController.java")).exists();
    }

    private static Path backendRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.isDirectory(cwd.resolve("src/main/java"))) {
            return cwd;
        }
        return cwd.resolve("backend");
    }

    private static Path repoRoot() {
        Path backend = backendRoot();
        return backend.getFileName().toString().equals("backend") ? backend.getParent() : backend;
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
