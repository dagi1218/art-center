package com.artcenter.auction.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuctionSaleOfferTest {

    @Test
    void acceptingOfferSetsPaymentDeadlineAndPaymentReportIsExplicitlySelfReported() {
        Instant now = Instant.parse("2026-12-29T12:00:00Z");
        AuctionSaleOffer offer = createOffer(now.plusSeconds(3600));
        Instant paymentDeadline = now.plusSeconds(7200);

        offer.accept(now, paymentDeadline);
        offer.reportPayment(true, now.plusSeconds(60));

        assertThat(offer.getStatus()).isEqualTo(AuctionOfferStatus.PAYMENT_REPORTED);
        assertThat(offer.getPaymentReportStatus()).isEqualTo(AuctionPaymentReportStatus.REPORTED_PAID);
        assertThat(offer.getPaymentReportDeadlineAt()).isEqualTo(paymentDeadline);
        assertThat(offer.getPaymentReportedAt()).isEqualTo(now.plusSeconds(60));
    }

    @Test
    void missedResponseDeadlineIsTerminalForThatOffer() {
        AuctionSaleOffer offer = createOffer(Instant.now().plusSeconds(3600));

        offer.missResponseDeadline();

        assertThat(offer.getStatus()).isEqualTo(AuctionOfferStatus.RESPONSE_DEADLINE_MISSED);
        assertThatThrownBy(() -> offer.accept(Instant.now(), Instant.now().plusSeconds(3600)))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void artistCanRecordFailedOutcomeAfterPaymentReportDeadlineMissed() {
        Instant now = Instant.now();
        AuctionSaleOffer offer = createOffer(now.plusSeconds(3600));
        offer.accept(now, now.plusSeconds(7200));
        offer.missPaymentReportDeadline();

        offer.reportOutcome(AuctionOfferStatus.FAILED, "Buyer did not complete the transfer");

        assertThat(offer.getStatus()).isEqualTo(AuctionOfferStatus.FAILED);
        assertThat(offer.getPaymentReportStatus()).isEqualTo(AuctionPaymentReportStatus.DEADLINE_MISSED);
        assertThat(offer.getFailureReason()).isEqualTo("Buyer did not complete the transfer");
    }

    private AuctionSaleOffer createOffer(Instant deadline) {
        Bid bid = Bid.create(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("125.00"));
        return AuctionSaleOffer.create(bid, deadline);
    }
}