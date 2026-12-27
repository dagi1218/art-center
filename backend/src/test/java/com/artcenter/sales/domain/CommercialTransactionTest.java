package com.artcenter.sales.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class CommercialTransactionTest {
    @Test
    void requiresBothParticipantsAndKeepsFirstConfirmationTimestampOnRetry() {
        UUID buyer=UUID.randomUUID(), artist=UUID.randomUUID();
        CommercialTransaction tx=CommercialTransaction.create(UUID.randomUUID(), CommercialTransaction.SourceType.DIRECT_SALE,
                UUID.randomUUID(),buyer,artist,UUID.randomUUID(),null,"Agreed terms",null,null,null);
        Instant first=Instant.parse("2026-12-27T10:00:00Z");
        Instant retry=Instant.parse("2026-12-27T10:01:00Z");
        assertThat(tx.confirm(buyer,first)).isFalse();
        assertThat(tx.confirm(buyer,retry)).isFalse();
        assertThat(tx.getStatus()).isEqualTo(CommercialTransaction.Status.AWAITING_CONFIRMATION);
        assertThat(tx.getBuyerConfirmedAt()).isEqualTo(first);
        assertThat(tx.getArtistConfirmedAt()).isNull();
        assertThat(tx.confirm(artist,retry)).isTrue();
        assertThat(tx.getStatus()).isEqualTo(CommercialTransaction.Status.COMPLETED);
        assertThat(tx.getCompletedAt()).isEqualTo(retry);
        assertThat(tx.confirm(artist,Instant.parse("2026-12-27T10:02:00Z"))).isFalse();
        assertThat(tx.getArtistConfirmedAt()).isEqualTo(retry);
    }
}
