
package com.artcenter.auction.application;

import com.artcenter.auction.api.BidResponse;
import com.artcenter.auction.api.PlaceBidRequest;
import com.artcenter.auction.api.PublicBidResponse;
import com.artcenter.auction.domain.BidStatus;
import com.artcenter.auction.api.BuyNowResponse;
import com.artcenter.auction.domain.AuctionOutcome;
import com.artcenter.auction.domain.AuctionStatus;
import com.artcenter.auction.domain.Bid;
import com.artcenter.auction.infrastructure.AuctionRepository;
import com.artcenter.auction.infrastructure.BidRepository;
import com.artcenter.communication.domain.Notification;
import com.artcenter.communication.infrastructure.NotificationAuditRepository;
import com.artcenter.communication.infrastructure.NotificationRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.idempotency.application.IdempotencyResult;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class BidServiceIntegrationTest {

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
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @Autowired
    private BidService bidService;

    @Autowired
    private BuyNowService buyNowService;

    @Autowired
    private AuctionOutcomeService auctionOutcomeService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationAuditRepository notificationAuditRepository;

    @MockitoBean
    private CurrentUserPort currentUserPort;

    private UUID artistId;
    private UUID buyerOneId;
    private UUID buyerTwoId;
    private UUID auctionId;

    private AuthenticatedUserSummary buyerOne;
    private AuthenticatedUserSummary buyerTwo;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM notifications");
        jdbcTemplate.update("DELETE FROM auction_bids");
        jdbcTemplate.update("DELETE FROM idempotency_keys");
        jdbcTemplate.update("DELETE FROM auctions");
        jdbcTemplate.update("DELETE FROM artworks");
        jdbcTemplate.update("DELETE FROM user_roles");
        jdbcTemplate.update("DELETE FROM users");

        artistId = UUID.randomUUID();
        buyerOneId = UUID.randomUUID();
        buyerTwoId = UUID.randomUUID();
        auctionId = UUID.randomUUID();

        insertUser(artistId, "artist@test.com");
        insertUser(buyerOneId, "buyer1@test.com");
        insertUser(buyerTwoId, "buyer2@test.com");

        insertBuyerRole(buyerOneId);
        insertBuyerRole(buyerTwoId);

        buyerOne = createBuyer(buyerOneId);
        buyerTwo = createBuyer(buyerTwoId);

        insertArtwork();
        insertAuction();

        when(currentUserPort.requireCurrentUser()).thenReturn(buyerOne);
    }

    private void insertUser(UUID id, String email) {
        jdbcTemplate.update("""
                INSERT INTO users (
                    id, email, first_name, last_name,
                    email_verified, phone_verified, account_status
                )
                VALUES (?, ?, 'Test', 'User', TRUE, TRUE, 'ACTIVE')
                """,
                id, email);
    }

    private void insertBuyerRole(UUID userId) {
        jdbcTemplate.update("""
                INSERT INTO user_roles (
                    id, user_id, role_type, authorization_state
                )
                VALUES (?, ?, 'BUYER', 'ACTIVE')
                """,
                UUID.randomUUID(), userId);
    }

    private AuthenticatedUserSummary createBuyer(UUID id) {
        return new AuthenticatedUserSummary(
                id,
                id + "@test.com",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER")
        );
    }

    private void insertArtwork() {
        jdbcTemplate.update("""
                INSERT INTO artworks (
                    id, artist_id, artist_name, title, medium,
                    dimensions, year_created, price_etb, image_url,
                    commercial_status, lifecycle_state, visibility,
                    authenticity_confirmed
                )
                VALUES (
                    ?, ?, 'Test Artist', 'Test Artwork', 'Oil',
                    '50x70 cm', 2025, 10000, 'https://example.com/art.jpg',
                    'Available', 'PUBLISHED', 'PUBLIC', TRUE
                )
                """,
                UUID.randomUUID(), artistId);
    }

    private void insertAuction() {
        jdbcTemplate.update("""
                INSERT INTO auctions (
                    id, artwork_id, artist_id,
                    starting_price, reserve_price, buy_now_price,
                    bid_increment, starts_at, ends_at, status
                )
                SELECT ?, id, ?, 1000, NULL, NULL,
                       100, NOW() - INTERVAL '1 hour',
                       NOW() + INTERVAL '1 hour', 'ACTIVE'
                FROM artworks
                WHERE artist_id = ?
                """,
                auctionId, artistId, artistId);
    }

    @Test
    void repeatedBidWithSameIdempotencyKeyShouldCreateOnlyOneBid() {
        UUID key = UUID.randomUUID();
        PlaceBidRequest request =
                new PlaceBidRequest(new BigDecimal("1000"));

        IdempotencyResult<BidResponse> first =
                bidService.placeBid(auctionId, request, key);

        IdempotencyResult<BidResponse> second =
                bidService.placeBid(auctionId, request, key);

        assertThat(first.status()).isEqualTo(201);
        assertThat(first.replayed()).isFalse();

        assertThat(second.status()).isEqualTo(201);
        assertThat(second.replayed()).isTrue();

        assertThat(second.body().id())
                .isEqualTo(first.body().id());

        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM auction_bids
                WHERE auction_id = ?
                """,
                Integer.class, auctionId);

        assertThat(count).isEqualTo(1);
    }

    @Test
    void closingAuctionDispatchesWinnerAndOutbidNotificationsWithAuditTrace() {
        bidRepository.saveAndFlush(Bid.create(auctionId, buyerOneId, new BigDecimal("1500")));
        bidRepository.saveAndFlush(Bid.create(auctionId, buyerTwoId, new BigDecimal("1400")));

        assertThat(auctionOutcomeService.finalizeExpiredAuction(
                auctionId,
                Instant.now().plusSeconds(7200)
        )).isTrue();

        List<Notification> allNotices = notificationRepository.findAll();
        assertThat(allNotices)
                .filteredOn(notification -> notification.getSourceEventType().equals("AUCTION_WINNER"))
                .singleElement()
                .satisfies(notification -> {
                    assertThat(notification.getRecipientId()).isEqualTo(buyerOneId);
                    assertThat(notification.isMandatory()).isTrue();
                });
        assertThat(allNotices)
                .filteredOn(notification -> notification.getSourceEventType().equals("AUCTION_OUTBID"))
                .singleElement()
                .satisfies(notification -> assertThat(notification.getRecipientId()).isEqualTo(buyerTwoId));
        assertThat(allNotices)
                .allSatisfy(notification -> assertThat(notificationAuditRepository
                        .findAll()
                        .stream()
                        .anyMatch(audit -> audit.getNotificationId().equals(notification.getId())))
                        .isTrue());
        assertThat(auctionRepository.findById(auctionId).orElseThrow().getOutcome())
                .isEqualTo(AuctionOutcome.BID_WON);
    }

    @Test
    void differentRequestWithSameIdempotencyKeyShouldConflict() {
        UUID key = UUID.randomUUID();

        bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                key
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> bidService.placeBid(
                        auctionId,
                        new PlaceBidRequest(new BigDecimal("1200")),
                        key
                )
        );

        assertThat(exception.getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        assertThat(bidRepository.findAllByAuctionIdOrderByCreatedAtDescIdDesc(auctionId))
                .hasSize(1);
    }

    @Test
    void rejectedBidShouldNotPersistBidOrIdempotencyRecord() {
        UUID key = UUID.randomUUID();

        assertThrows(
                RuntimeException.class,
                () -> bidService.placeBid(
                        auctionId,
                        new PlaceBidRequest(new BigDecimal("900")),
                        key
                )
        );

        Integer bidCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auction_bids WHERE auction_id = ?
                """,
                Integer.class, auctionId);

        Integer idempotencyCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM idempotency_keys
                WHERE idempotency_key = ?
                  AND operation = 'PLACE_BID'
                """,
                Integer.class, key.toString());

        assertThat(bidCount).isZero();
        assertThat(idempotencyCount).isZero();
    }

    @Test
    void publicBidHistoryShouldNotExposeBidderIdentity() {
        bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                UUID.randomUUID()
        );

        List<PublicBidResponse> history =
                bidService.getPublicBidHistory(auctionId);

        assertThat(history).hasSize(1);

        PublicBidResponse publicBid = history.get(0);

        assertThat(publicBid.amount())
                .isEqualByComparingTo("1000");

        assertThat(publicBid.createdAt()).isNotNull();
        assertThat(PublicBidResponse.class.getRecordComponents())
                .extracting(component -> component.getName())
                .doesNotContain("bidderId");
        assertThat(publicBid.status()).isEqualTo(BidStatus.ACTIVE);
    }

    @Test
    void shouldWithdrawOwnBidAndKeepItInPublicHistory() {
        IdempotencyResult<BidResponse> result = bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                UUID.randomUUID()
        );

        bidService.withdrawBid(auctionId, result.body().id());

        String status = jdbcTemplate.queryForObject("""
                SELECT status
                FROM auction_bids
                WHERE id = ?
                """,
                String.class, result.body().id());

        assertThat(status).isEqualTo("WITHDRAWN");

        List<PublicBidResponse> history =
                bidService.getPublicBidHistory(auctionId);

        assertThat(history).hasSize(1);
        assertThat(history.get(0).id()).isEqualTo(result.body().id());
        assertThat(history.get(0).status()).isEqualTo(BidStatus.WITHDRAWN);
    }

    @Test
    void shouldRejectWithdrawalWhenBidBelongsToAnotherBuyer() {
        IdempotencyResult<BidResponse> result = bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                UUID.randomUUID()
        );

        when(currentUserPort.requireCurrentUser()).thenReturn(buyerTwo);

        assertThatThrownBy(() ->
                bidService.withdrawBid(auctionId, result.body().id())
        ).isInstanceOf(DomainException.class);

        String status = jdbcTemplate.queryForObject("""
                SELECT status
                FROM auction_bids
                WHERE id = ?
                """,
                String.class, result.body().id());

        assertThat(status).isEqualTo("ACTIVE");
    }

    @Test
    void shouldRejectWithdrawalAfterAuctionEndTime() {
        IdempotencyResult<BidResponse> result = bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                UUID.randomUUID()
        );

        jdbcTemplate.update("""
                UPDATE auctions
                SET ends_at = NOW() - INTERVAL '1 minute'
                WHERE id = ?
                """,
                auctionId);

        assertThatThrownBy(() ->
                bidService.withdrawBid(auctionId, result.body().id())
        ).isInstanceOf(DomainException.class);

        String status = jdbcTemplate.queryForObject("""
                SELECT status
                FROM auction_bids
                WHERE id = ?
                """,
                String.class, result.body().id());

        assertThat(status).isEqualTo("ACTIVE");
    }

    @Test
    void shouldRejectWithdrawalWhenBidIsAlreadyWithdrawn() {
        IdempotencyResult<BidResponse> result = bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                UUID.randomUUID()
        );

        UUID bidId = result.body().id();

        bidService.withdrawBid(auctionId, bidId);

        assertThatThrownBy(() ->
                bidService.withdrawBid(auctionId, bidId)
        ).isInstanceOf(DomainException.class);
    }


    @Test
    void withdrawnHighestBidShouldNotAffectNextMinimumBid() {
        // Buyer one places the first bid: 1000.
        bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                UUID.randomUUID()
        );

        // Buyer two places the higher bid: 1200.
        when(currentUserPort.requireCurrentUser()).thenReturn(buyerTwo);

        IdempotencyResult<BidResponse> highestBid = bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1200")),
                UUID.randomUUID()
        );

        // Buyer two withdraws their bid.
        bidService.withdrawBid(auctionId, highestBid.body().id());

        // Buyer one should now be able to bid 1100.
        when(currentUserPort.requireCurrentUser()).thenReturn(buyerOne);

        IdempotencyResult<BidResponse> nextBid = bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1100")),
                UUID.randomUUID()
        );

        assertThat(nextBid.body().amount())
                .isEqualByComparingTo("1100");

        assertThat(bidService.getPublicBidHistory(auctionId))
                .hasSize(3);
        }

    
    @Test
    void concurrentBidsShouldRespectLatestMinimumBid() throws Exception {
        UUID firstKey = UUID.randomUUID();
        UUID secondKey = UUID.randomUUID();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Callable<IdempotencyResult<BidResponse>> firstOperation = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start signal timed out");
                }

                return bidService.placeBid(
                        auctionId,
                        new PlaceBidRequest(new BigDecimal("1000")),
                        firstKey
                );
            };

            Callable<IdempotencyResult<BidResponse>> secondOperation = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start signal timed out");
                }

                return bidService.placeBid(
                        auctionId,
                        new PlaceBidRequest(new BigDecimal("1000")),
                        secondKey
                );
            };

            when(currentUserPort.requireCurrentUser())
                    .thenReturn(buyerOne, buyerTwo);

            Future<IdempotencyResult<BidResponse>> first =
                    executor.submit(firstOperation);

            Future<IdempotencyResult<BidResponse>> second =
                    executor.submit(secondOperation);

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            int successfulBids = 0;
            int rejectedBids = 0;

            for (Future<IdempotencyResult<BidResponse>> future :
                    List.of(first, second)) {
                try {
                    IdempotencyResult<BidResponse> result =
                            future.get(30, TimeUnit.SECONDS);

                    assertThat(result.status()).isEqualTo(201);
                    successfulBids++;

                } catch (ExecutionException exception) {
                    assertThat(exception.getCause())
                            .isInstanceOf(
                                    com.artcenter.common.exception.DomainException.class
                            );

                    var domainException =
                            (com.artcenter.common.exception.DomainException)
                                    exception.getCause();

                    assertThat(domainException.getMessage())
                            .contains("minimum acceptable bid is 1100.00");

                    rejectedBids++;
                }
            }

            assertThat(successfulBids).isEqualTo(1);
            assertThat(rejectedBids).isEqualTo(1);

            assertThat(
                    bidRepository.findAllByAuctionIdOrderByCreatedAtDescIdDesc(auctionId)
            ).hasSize(1);

        } finally {
            executor.shutdownNow();
        }
    }

    @Test
     void buyNowAfterBidClosesAuctionAndOverridesPendingBidOutcome() {
        // Arrange: enable buy-now for this auction.
        jdbcTemplate.update(
                "UPDATE auctions SET buy_now_price = 5000 WHERE id = ?",
                auctionId
        );

        // Act 1: place a valid bid.
        bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                UUID.randomUUID()
        );

        // Confirm the bid remains in the database.
        Integer bidCountBeforeBuyNow = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auction_bids WHERE auction_id = ?",
                Integer.class,
                auctionId
        );

        assertThat(bidCountBeforeBuyNow).isEqualTo(1);

        // Act 2: select buy-now while the auction is still active.
        UUID idempotencyKey = UUID.randomUUID();

        IdempotencyResult<BuyNowResponse> result =
                buyNowService.buyNow(auctionId, idempotencyKey);

        BuyNowResponse response = result.body();

        // Assert: buy-now is the final outcome.
        assertThat(result.status()).isEqualTo(200);
        assertThat(response.outcome()).isEqualTo(AuctionOutcome.BUY_NOW);
        assertThat(response.buyerId()).isEqualTo(buyerOneId);
        assertThat(response.amount()).isEqualByComparingTo("5000");
        assertThat(response.replayed()).isFalse();

        // Assert: auction is closed with the buy-now winner.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM auctions WHERE id = ?",
                String.class,
                auctionId
        )).isEqualTo(AuctionStatus.CLOSED.name());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT outcome FROM auctions WHERE id = ?",
                String.class,
                auctionId
        )).isEqualTo(AuctionOutcome.BUY_NOW.name());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT winner_id FROM auctions WHERE id = ?",
                UUID.class,
                auctionId
        )).isEqualTo(buyerOneId);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT winning_amount FROM auctions WHERE id = ?",
                BigDecimal.class,
                auctionId
        )).isEqualByComparingTo("5000");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT winning_bid_id FROM auctions WHERE id = ?",
                UUID.class,
                auctionId
        )).isNull();

        // Assert: the original bid is retained as historical data.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auction_bids WHERE auction_id = ?",
                Integer.class,
                auctionId
        )).isEqualTo(1);

        // Assert: artwork is reserved, not marked as sold.
        UUID artworkId = jdbcTemplate.queryForObject(
                "SELECT artwork_id FROM auctions WHERE id = ?",
                UUID.class,
                auctionId
        );

        assertThat(jdbcTemplate.queryForObject(
                "SELECT commercial_status FROM artworks WHERE id = ?",
                String.class,
                artworkId
        )).isEqualTo("Reserved");
    }

    @Test
     void bidAfterBuyNowIsRejected() {
        // Arrange
        jdbcTemplate.update(
                "UPDATE auctions SET buy_now_price = 5000 WHERE id = ?",
                auctionId
        );

        // Act: buy-now closes the auction first.
        buyNowService.buyNow(auctionId, UUID.randomUUID());

        // Assert: subsequent bid is rejected.
        assertThatThrownBy(() -> bidService.placeBid(
                auctionId,
                new PlaceBidRequest(new BigDecimal("1000")),
                UUID.randomUUID()
        )).isInstanceOf(DomainException.class);

        // Confirm no bid was persisted.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auction_bids WHERE auction_id = ?",
                Integer.class,
                auctionId
        )).isZero();

        // Confirm buy-now remains the final outcome.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT outcome FROM auctions WHERE id = ?",
                String.class,
                auctionId
        )).isEqualTo(AuctionOutcome.BUY_NOW.name());
     }

}
