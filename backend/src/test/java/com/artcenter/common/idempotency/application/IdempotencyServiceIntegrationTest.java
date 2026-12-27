
package com.artcenter.common.idempotency.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.springframework.http.HttpStatus;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class IdempotencyServiceIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
        new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name",
                postgres::getDriverClassName);

        // Run the actual PostgreSQL migrations against Testcontainers.
        registry.add("spring.flyway.enabled", () -> true);

        // Let Flyway manage the schema instead of Hibernate.
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @Autowired
    private IdempotencyService idempotencyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM idempotency_keys");
    }

    @Test
    void firstExecutionShouldRunActionAndStoreResponse() {
        UUID actorId = UUID.randomUUID();
        UUID key = UUID.randomUUID();

        Map<String, Object> request = Map.of(
                "auctionId", UUID.randomUUID().toString(),
                "amount", 1500
        );

        AtomicInteger executions = new AtomicInteger();

        IdempotencyResult<Map> result = idempotencyService.execute(
                actorId,
                "SUBMIT_BID",
                key,
                request,
                201,
                Map.class,
                () -> {
                    executions.incrementAndGet();
                    return Map.of("bidId", "bid-123");
                }
        );

        assertThat(result.status()).isEqualTo(201);
        assertThat(result.body()).containsEntry("bidId", "bid-123");
        assertThat(result.replayed()).isFalse();
        assertThat(executions.get()).isEqualTo(1);

        Integer storedRecords = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_keys
                WHERE idempotency_key = ?
                  AND operation = ?
                """,
                Integer.class,
                key.toString(),
                "SUBMIT_BID"
        );

        assertThat(storedRecords).isEqualTo(1);
    }

    @Test
    void repeatedRequestShouldReplayOriginalResponseWithoutExecutingAgain() {
        UUID actorId = UUID.randomUUID();
        UUID key = UUID.randomUUID();

        Map<String, Object> request = Map.of(
                "auctionId", UUID.randomUUID().toString(),
                "amount", 1500
        );

        AtomicInteger executions = new AtomicInteger();

        var firstResult = idempotencyService.execute(
                actorId,
                "SUBMIT_BID",
                key,
                request,
                201,
                Map.class,
                () -> {
                    executions.incrementAndGet();
                    return Map.of("bidId", "bid-123");
                }
        );

        var secondResult = idempotencyService.execute(
                actorId,
                "SUBMIT_BID",
                key,
                request,
                201,
                Map.class,
                () -> {
                    executions.incrementAndGet();
                    return Map.of("bidId", "different-bid");
                }
        );

        assertThat(firstResult.replayed()).isFalse();

        assertThat(secondResult.status()).isEqualTo(201);
        assertThat(secondResult.body()).containsEntry("bidId", "bid-123");
        assertThat(secondResult.replayed()).isTrue();

        assertThat(executions.get()).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentRequestShouldReturnConflict() {
        UUID actorId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        Map<String, Object> firstRequest = Map.of(
                "auctionId", "auction-123",
                "amount", 500
        );

        Map<String, Object> differentRequest = Map.of(
                "auctionId", "auction-123",
                "amount", 700
        );

        AtomicInteger actionCalls = new AtomicInteger();

        idempotencyService.execute(
                actorId,
                "SUBMIT_BID",
                idempotencyKey,
                firstRequest,
                201,
                Map.class,
                () -> {
                    actionCalls.incrementAndGet();
                    return Map.of("bidId", "bid-123");
                }
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> idempotencyService.execute(
                        actorId,
                        "SUBMIT_BID",
                        idempotencyKey,
                        differentRequest,
                        201,
                        Map.class,
                        () -> {
                            actionCalls.incrementAndGet();
                            return Map.of("bidId", "bid-456");
                        }
                )
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertEquals(1, actionCalls.get());
    }

    @Test
    void sameKeyUsedByDifferentActorShouldReturnConflict() {
        UUID firstActor = UUID.randomUUID();
        UUID secondActor = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        Map<String, Object> request = Map.of(
                "auctionId", "auction-123",
                "amount", 500
        );

        AtomicInteger actionCalls = new AtomicInteger();

        idempotencyService.execute(
                firstActor,
                "SUBMIT_BID",
                idempotencyKey,
                request,
                201,
                Map.class,
                () -> {
                    actionCalls.incrementAndGet();
                    return Map.of("bidId", "bid-123");
                }
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> idempotencyService.execute(
                        secondActor,
                        "SUBMIT_BID",
                        idempotencyKey,
                        request,
                        201,
                        Map.class,
                        () -> {
                            actionCalls.incrementAndGet();
                            return Map.of("bidId", "bid-456");
                        }
                )
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertEquals(1, actionCalls.get());
    }

    @Test
    void failedActionShouldRollbackIdempotencyRecord() {
        UUID actorId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        Map<String, Object> request = Map.of(
                "auctionId", "auction-123",
                "amount", 500
        );

        assertThrows(
                IllegalStateException.class,
                () -> idempotencyService.execute(
                        actorId,
                        "SUBMIT_BID",
                        idempotencyKey,
                        request,
                        201,
                        Map.class,
                        () -> {
                            throw new IllegalStateException("Simulated operation failure");
                        }
                )
        );

        Integer recordCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_keys
                WHERE idempotency_key = ?
                AND operation = ?
                """,
                Integer.class,
                idempotencyKey.toString(),
                "SUBMIT_BID"
        );

        assertEquals(0, recordCount);
    }
    @Test
    void failedOperationShouldAllowRetryWithSameKey() {
        UUID actorId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        Map<String, Object> request = Map.of(
                "auctionId", "auction-123",
                "amount", 500
        );

        AtomicInteger actionCalls = new AtomicInteger();

        assertThrows(
                IllegalStateException.class,
                () -> idempotencyService.execute(
                        actorId,
                        "SUBMIT_BID",
                        idempotencyKey,
                        request,
                        201,
                        Map.class,
                        () -> {
                            actionCalls.incrementAndGet();
                            throw new IllegalStateException("Temporary failure");
                        }
                )
        );

        IdempotencyResult<Map> result = idempotencyService.execute(
                actorId,
                "SUBMIT_BID",
                idempotencyKey,
                request,
                201,
                Map.class,
                () -> {
                    actionCalls.incrementAndGet();
                    return Map.of("bidId", "bid-123");
                }
        );

        assertEquals(201, result.status());
        assertEquals(Map.of("bidId", "bid-123"), result.body());
        assertEquals(false, result.replayed());
        assertEquals(2, actionCalls.get());
    }

    @Test
    void completedOperationShouldPersistResponseAndCompletionTimestamp() {
        UUID actorId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        Map<String, Object> request = Map.of(
                "auctionId", "auction-123",
                "amount", 500
        );

        idempotencyService.execute(
                actorId,
                "SUBMIT_BID",
                idempotencyKey,
                request,
                201,
                Map.class,
                () -> Map.of("bidId", "bid-123")
        );

        Map<String, Object> storedRecord = jdbcTemplate.queryForMap(
                """
                SELECT response_status, response_body,
                    processing_status, completed_at
                FROM idempotency_keys
                WHERE idempotency_key = ?
                AND operation = ?
                """,
                idempotencyKey.toString(),
                "SUBMIT_BID"
        );

        assertEquals(201, ((Number) storedRecord.get("response_status")).intValue());
        assertTrue(storedRecord.get("response_body").toString().contains("bid-123"));
        assertEquals("COMPLETED", storedRecord.get("processing_status"));
        assertNotNull(storedRecord.get("completed_at"));
    }

    @Test
    void invalidArgumentsShouldReturnBadRequest() {
        UUID actorId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        Map<String, Object> request = Map.of("amount", 500);

        assertBadRequest(() -> idempotencyService.execute(
                null, "SUBMIT_BID", idempotencyKey,
                request, 201, Map.class, Map::of
        ));

        assertBadRequest(() -> idempotencyService.execute(
                actorId, " ", idempotencyKey,
                request, 201, Map.class, Map::of
        ));

        assertBadRequest(() -> idempotencyService.execute(
                actorId, "SUBMIT_BID", null,
                request, 201, Map.class, Map::of
        ));

        assertBadRequest(() -> idempotencyService.execute(
                actorId, "SUBMIT_BID", idempotencyKey,
                request, 300, Map.class, Map::of
        ));

        assertBadRequest(() -> idempotencyService.execute(
                actorId, "SUBMIT_BID", idempotencyKey,
                request, 201, null, Map::of
        ));

        assertBadRequest(() -> idempotencyService.execute(
                actorId, "SUBMIT_BID", idempotencyKey,
                request, 201, Map.class, null
        ));
    }

    private void assertBadRequest(Runnable action) {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                action::run
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void concurrentRequestsWithSameKeyShouldExecuteActionOnlyOnce()
            throws Exception {

        UUID actorId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        Map<String, Object> request = Map.of(
                "auctionId", "auction-123",
                "amount", 500
        );

        AtomicInteger actionCalls = new AtomicInteger();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch actionEntered = new CountDownLatch(1);
        CountDownLatch releaseAction = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Callable<IdempotencyResult<Map>> operation = () -> {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start signal timed out");
                }

                return idempotencyService.execute(
                        actorId,
                        "SUBMIT_BID",
                        idempotencyKey,
                        request,
                        201,
                        Map.class,
                        () -> {
                            actionCalls.incrementAndGet();
                            actionEntered.countDown();

                            try {
                                if (!releaseAction.await(10, TimeUnit.SECONDS)) {
                                    throw new IllegalStateException(
                                            "Action release timed out"
                                    );
                                }
                            } catch (InterruptedException exception) {
                                Thread.currentThread().interrupt();
                                throw new IllegalStateException(exception);
                            }

                            return Map.of("bidId", "bid-123");
                        }
                );
            };

            Future<IdempotencyResult<Map>> first =
                    executor.submit(operation);

            Future<IdempotencyResult<Map>> second =
                    executor.submit(operation);

            assertTrue(ready.await(10, TimeUnit.SECONDS));

            start.countDown();

            assertTrue(actionEntered.await(10, TimeUnit.SECONDS));

            // Keep the first transaction open while the other request proceeds.
            releaseAction.countDown();

            IdempotencyResult<Map> firstResult =
                    first.get(20, TimeUnit.SECONDS);

            IdempotencyResult<Map> secondResult =
                    second.get(20, TimeUnit.SECONDS);

            assertEquals(1, actionCalls.get());

            assertEquals(201, firstResult.status());
            assertEquals(201, secondResult.status());

            assertEquals(firstResult.body(), secondResult.body());

            assertNotEquals(
                    firstResult.replayed(),
                    secondResult.replayed()
            );

        } finally {
            releaseAction.countDown();
            executor.shutdownNow();
        }
    }
}
